package com.togeki.jobmanager.experience;

import java.net.IDN;
import java.net.URI;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.company.Company;
import com.togeki.jobmanager.user.CurrentUserService;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.HashMap;

import org.springframework.data.domain.PageRequest;

@Service
public class ExperiencePostService {

    private final ExperienceRepository experienceRepository;
    private final ExperienceQuestionRepository privateQuestionRepository;
    private final ExperiencePostRepository postRepository;
    private final ExperiencePostQuestionRepository postQuestionRepository;
    private final ApplicationService applicationService;
    private final CurrentUserService currentUserService;
    private final Validator validator;

    public ExperiencePostService(
            ExperienceRepository experienceRepository,
            ExperienceQuestionRepository privateQuestionRepository,
            ExperiencePostRepository postRepository,
            ExperiencePostQuestionRepository postQuestionRepository,
            ApplicationService applicationService,
            CurrentUserService currentUserService,
            Validator validator) {

        this.experienceRepository = experienceRepository;
        this.privateQuestionRepository = privateQuestionRepository;
        this.postRepository = postRepository;
        this.postQuestionRepository = postQuestionRepository;
        this.applicationService = applicationService;
        this.currentUserService = currentUserService;
        this.validator = validator;
    }


    // Immutable snapshot containing only shareable fields
    public record Snapshot(
            String companyName,
            String companyDomain,
            String positionName,
            Short recruitmentYear,
            String title,
            String experienceType,
            LocalDate experiencedMonth,
            String format,
            Integer durationMinutes,
            String result,
            String content,
            String advice,
            List<String> questions) {

        public Snapshot {
            questions = List.copyOf(questions);
        }
    }

    // Read-only community view without private identifiers
    public record CommunityPostView(
            Snapshot snapshot,
            String matchLabel) {
    }

    // A bounded page of shared experiences
    public record CommunityPage(
            List<CommunityPostView> posts,
            String year,
            String type,
            int page,
            boolean hasPrevious,
            boolean hasNext) {

        public CommunityPage {
            posts = List.copyOf(posts);
        }
    }

    private static final int COMMUNITY_PAGE_SIZE = 20;

    private static final int MAX_COMMUNITY_PAGE = 1000;

    private static final Set<String> COMMUNITY_TYPES =
            Set.of(
                "INTERVIEW",
                "EXAM",
                "BRIEFING",
                "DOCUMENT",
                "GROUP_DISCUSSION",
                "OTHER");

    // Server-created preview bound to an owned experience
    public static final class Preview {

        private final Long userId;
        private final Long applicationId;
        private final Long experienceId;
        private final String expectedPublicId;
        private final Snapshot previousSnapshot;
        private final Snapshot snapshot;

        private Preview(
                Long userId,
                Long applicationId,
                Long experienceId,
                String expectedPublicId,
                Snapshot previousSnapshot,
                Snapshot snapshot) {

            this.userId = userId;
            this.applicationId = applicationId;
            this.experienceId = experienceId;
            this.expectedPublicId = expectedPublicId;
            this.previousSnapshot = previousSnapshot;
            this.snapshot = snapshot;
        }

        public Snapshot getSnapshot() {
            return snapshot;
        }

        public boolean isUpdate() {
            return expectedPublicId != null;
        }
    }


    // 1. Prepare an editable sharing draft
    @Transactional(readOnly = true)
    public ExperiencePostForm createDraft(
            Long applicationId,
            Long experienceId) {

        Long userId =
                currentUserService.requireUserId();

        Application application =
                applicationService.findById(applicationId);

        SelectionExperience experience =
                findOwnedExperience(
                        applicationId,
                        experienceId,
                        userId);

        // Always edit the existing snapshot when already published
        var existing = postRepository.findOwnedPost(
                experienceId,
                applicationId,
                userId);

        if (existing.isPresent()) {

            List<ExperiencePostQuestion> questions =
                    postQuestionRepository.findOwnedQuestions(
                            experienceId,
                            applicationId,
                            userId);

            return toForm(
                    toSnapshot(existing.get(), questions));
        }

        ExperiencePostForm form =
                new ExperiencePostForm();

        Company company = application.getCompany();

        form.setCompanyName(company.getName());

        form.setCompanyDomain(
                extractCompanyDomain(
                        company.getWebsiteUrl()));

        form.setPositionName(
                application.getPositionName());

        form.setRecruitmentYear(
                application.getRecruitmentYear());

        form.setTitle(experience.getTitle());

        form.setExperienceType(
                experience.getExperienceType());

        if (experience.getExperiencedAt() != null) {

            form.setExperiencedMonth(
                    YearMonth.from(
                            experience.getExperiencedAt())
                            .toString());
        }

        form.setFormat(experience.getFormat());

        form.setDurationMinutes(
                experience.getDurationMinutes());

        // Do not automatically copy private notes,
        // answers, reflections or selection results
        List<ExperienceQuestion> privateQuestions =
                privateQuestionRepository
                    .findByExperience_Application_UserIdAndExperience_Application_IdAndExperience_IdOrderBySortOrderAscIdAsc(
                            userId,
                            applicationId,
                            experienceId);

        List<ExperiencePostQuestionForm> questions =
                new ArrayList<>();

        for (ExperienceQuestion question : privateQuestions) {

            questions.add(
                    questionForm(
                            question.getQuestion(),
                            false));
        }

        form.setQuestions(questions);

        return form;
    }


    // 2. Validate input and prepare an immutable preview
    @Transactional(readOnly = true)
    public Preview preparePreview(
            Long applicationId,
            Long experienceId,
            ExperiencePostForm form) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        findOwnedExperience(
                applicationId,
                experienceId,
                userId);

        Snapshot snapshot =
                normalizeForm(form);

        var existing =
                postRepository.findOwnedPost(
                        experienceId,
                        applicationId,
                        userId);

        String expectedPublicId = null;
        Snapshot previousSnapshot = null;

        if (existing.isPresent()) {

            ExperiencePost post = existing.get();

            expectedPublicId = post.getPublicId();

            previousSnapshot = toSnapshot(
                    post,
                    postQuestionRepository.findOwnedQuestions(
                            experienceId,
                            applicationId,
                            userId));
        }

        // Preparing a preview never persists anything
        return new Preview(
                userId,
                applicationId,
                experienceId,
                expectedPublicId,
                previousSnapshot,
                snapshot);
    }


    // 3. Publish or update an explicitly confirmed preview
    @Transactional
    public String publish(
            Long applicationId,
            Long experienceId,
            Preview preview,
            boolean confirmed) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        if (preview == null || !confirmed) {

            throw new IllegalArgumentException(
                    "共有内容を確認してください。");
        }

        // The preview must belong to this exact user and experience
        if (!Objects.equals(preview.userId, userId)
                || !Objects.equals(
                        preview.applicationId, applicationId)
                || !Objects.equals(
                        preview.experienceId, experienceId)) {

            throw new NoSuchElementException(
                    "Sharing preview not found.");
        }

        // Lock the private experience before accessing its post
        SelectionExperience experience =
                findOwnedForUpdate(
                        applicationId,
                        experienceId,
                        userId);

        var existing =
                postRepository.findOwnedPostForUpdate(
                        experienceId,
                        applicationId,
                        userId);

        String currentPublicId =
                existing.map(ExperiencePost::getPublicId)
                        .orElse(null);

        // Reject previews created before a publish or withdrawal
        if (!Objects.equals(
                preview.expectedPublicId,
                currentPublicId)) {

            throw stalePreview();
        }

        ExperiencePost post;
        List<ExperiencePostQuestion> oldQuestions =
                List.of();

        if (existing.isPresent()) {

            post = existing.get();

            oldQuestions =
                    postQuestionRepository
                        .findOwnedQuestionsForUpdate(
                                experienceId,
                                applicationId,
                                userId);

            // Reject previews when published content has changed
            Snapshot currentSnapshot =
                    toSnapshot(post, oldQuestions);

            if (!Objects.equals(
                    preview.previousSnapshot,
                    currentSnapshot)) {

                throw stalePreview();
            }

        } else {

            post = new ExperiencePost(experience);
        }

        // Persist only the approved snapshot
        Snapshot snapshot = preview.snapshot;

        applySnapshot(post, snapshot);

        // Remove existing questions before reusing sort orders
        removeQuestions(oldQuestions);

        post.markUpdated();

        postRepository.saveAndFlush(post);

        saveQuestions(post, snapshot.questions());

        return post.getPublicId();
    }


    // 4. Withdraw a published snapshot
    @Transactional
    public void withdraw(
            Long applicationId,
            Long experienceId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        // Use the same lock order as publication
        findOwnedForUpdate(
                applicationId,
                experienceId,
                userId);

        var existing =
                postRepository.findOwnedPostForUpdate(
                        experienceId,
                        applicationId,
                        userId);

        // An already withdrawn post needs no additional action
        if (existing.isEmpty()) {
            return;
        }

        List<ExperiencePostQuestion> questions =
                postQuestionRepository
                    .findOwnedQuestionsForUpdate(
                            experienceId,
                            applicationId,
                            userId);

        removeQuestions(questions);

        postRepository.delete(existing.get());

        postRepository.flush();
    }


    // 5. Load the publication status for an owned application
    @Transactional(readOnly = true)
    public Set<Long> findPublishedExperienceIds(
            Long applicationId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        return Set.copyOf(
                postRepository.findPublishedExperienceIds(
                        applicationId,
                        userId));
    }

    // 6. Read shared experiences for an owned application
    @Transactional(readOnly = true)
    public CommunityPage findCommunityPosts(
            Long applicationId,
            String requestedYear,
            String requestedType,
            int requestedPage) {

        currentUserService.requireUserId();

        // Derive matching conditions from the owned application
        Application application =
                applicationService.findById(applicationId);

        Company company = application.getCompany();

        String companyName;

        try {

            companyName = normalizeCompanyName(
                    company.getName());

        } catch (IllegalArgumentException ex) {

            // A legacy name may not be usable after normalization
            companyName = null;
        }

        String companyDomain =
                extractCompanyDomain(
                        company.getWebsiteUrl());

        Short recruitmentYear =
                parseCommunityYear(requestedYear);

        String experienceType =
                COMMUNITY_TYPES.contains(
                    requestedType == null ? "" : requestedType)
                    ? requestedType
                    : null;

        String yearFilter =
                recruitmentYear == null
                    ? ""
                    : recruitmentYear.toString();

        String typeFilter =
                experienceType == null
                    ? "all"
                    : experienceType;

        int page = Math.max(
                0,
                Math.min(requestedPage, MAX_COMMUNITY_PAGE));

        if (companyName == null && companyDomain == null) {

            return new CommunityPage(
                    List.of(),
                    yearFilter,
                    typeFilter,
                    0,
                    false,
                    false);
        }

        var result = postRepository.findCommunityPosts(
                companyName,
                companyDomain,
                recruitmentYear,
                experienceType,
                PageRequest.of(
                    page,
                    COMMUNITY_PAGE_SIZE));

        List<ExperiencePost> posts =
                result.getContent();

        // Batch-load only questions from selected public snapshots
        Map<Long, List<ExperiencePostQuestion>> questionsByPost =
                new HashMap<>();

        if (!posts.isEmpty()) {

            List<Long> postIds = posts.stream()
                    .map(ExperiencePost::getId)
                    .toList();

            for (ExperiencePostQuestion question :
                    postQuestionRepository
                        .findCommunityQuestions(postIds)) {

                questionsByPost
                    .computeIfAbsent(
                        question.getPost().getId(),
                        key -> new ArrayList<>())
                    .add(question);
            }
        }

        List<CommunityPostView> views =
                new ArrayList<>();

        for (ExperiencePost post : posts) {

            boolean nameMatch =
                    companyName != null
                    && companyName.equals(
                        post.getCompanyNameNormalized());

            boolean domainMatch =
                    companyDomain != null
                    && companyDomain.equals(
                        post.getCompanyDomain());

            // Defensive check against inconsistent matching
            if (!nameMatch && !domainMatch) {

                continue;
            }

            String matchLabel;

            if (nameMatch && domainMatch) {

                matchLabel = "企業名・ドメイン一致";

            } else if (domainMatch) {

                matchLabel = "ドメイン一致";

            } else if (companyDomain != null
                    && post.getCompanyDomain() != null) {

                matchLabel = "企業名一致・ドメイン相違";

            } else {

                matchLabel = "企業名一致";
            }

            List<ExperiencePostQuestion> questions =
                    questionsByPost.getOrDefault(
                            post.getId(),
                            List.of());

            views.add(
                new CommunityPostView(
                    toSnapshot(post, questions),
                    matchLabel));
        }

        return new CommunityPage(
                views,
                yearFilter,
                typeFilter,
                page,
                page > 0,
                result.hasNext()
                    && page < MAX_COMMUNITY_PAGE);
    }


    // Accept only recruitment years supported by the sharing form
    private Short parseCommunityYear(String value) {

        if (value == null
                || !value.matches("[0-9]{4}")) {

            return null;
        }

        int year = Integer.parseInt(value);

        if (year < 2000 || year > 2100) {

            return null;
        }

        return (short) year;
    }

    // Verify ownership when reading a private experience
    private SelectionExperience findOwnedExperience(
            Long applicationId,
            Long experienceId,
            Long userId) {

        return experienceRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                        experienceId,
                        userId,
                        applicationId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Experience not found."));
    }


    // Verify ownership and acquire the parent write lock
    private SelectionExperience findOwnedForUpdate(
            Long applicationId,
            Long experienceId,
            Long userId) {

        return experienceRepository.findOwnedForUpdate(
                experienceId,
                applicationId,
                userId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Experience not found."));
    }


    // Validate and normalize shareable fields
    private Snapshot normalizeForm(
            ExperiencePostForm form) {

        if (form == null) {

            throw new IllegalArgumentException(
                    "共有内容を入力してください。");
        }

        var violations = validator.validate(form);

        if (!violations.isEmpty()) {

            throw new IllegalArgumentException(
                    violations.iterator()
                            .next()
                            .getMessage());
        }

        String companyName =
                blankToNull(form.getCompanyName());

        normalizeCompanyName(companyName);

        String domain =
                normalizeDomain(form.getCompanyDomain());

        String title =
                blankToNull(form.getTitle());

        if (title == null) {

            throw new IllegalArgumentException(
                    "タイトルを入力してください。");
        }

        LocalDate month = null;

        if (blankToNull(
                form.getExperiencedMonth()) != null) {

            month = YearMonth.parse(
                    form.getExperiencedMonth())
                    .atDay(1);
        }

        List<String> questions =
                new ArrayList<>();

        for (ExperiencePostQuestionForm item
                : form.getQuestions()) {

            if (!item.isSelected()) {
                continue;
            }

            String question =
                    blankToNull(item.getQuestion());

            if (question == null) {

                throw new IllegalArgumentException(
                        "共有する質問を入力してください。");
            }

            questions.add(question);
        }

        String content =
                blankToNull(form.getContent());

        String advice =
                blankToNull(form.getAdvice());

        // Do not publish an empty experience containing
        // only metadata such as a company name and title
        if (questions.isEmpty()
                && content == null
                && advice == null) {

            throw new IllegalArgumentException(
                    "質問、共有内容、アドバイスのいずれかを入力してください。");
        }

        return new Snapshot(
                companyName,
                domain,
                blankToNull(form.getPositionName()),
                form.getRecruitmentYear(),
                title,
                form.getExperienceType(),
                month,
                blankToNull(form.getFormat()),
                form.getDurationMinutes(),
                blankToNull(form.getResult()),
                content,
                advice,
                questions);
    }


    // Copy only approved fields into the published entity
    private void applySnapshot(
            ExperiencePost post,
            Snapshot snapshot) {

        post.setCompanyName(
                snapshot.companyName());

        post.setCompanyNameNormalized(
                normalizeCompanyName(
                        snapshot.companyName()));

        post.setCompanyDomain(
                snapshot.companyDomain());

        post.setPositionName(
                snapshot.positionName());

        post.setRecruitmentYear(
                snapshot.recruitmentYear());

        post.setTitle(snapshot.title());

        post.setExperienceType(
                snapshot.experienceType());

        post.setExperiencedMonth(
                snapshot.experiencedMonth());

        post.setFormat(snapshot.format());

        post.setDurationMinutes(
                snapshot.durationMinutes());

        post.setResult(snapshot.result());

        post.setContent(snapshot.content());

        post.setAdvice(snapshot.advice());
    }


    // Convert an existing post to a detached snapshot
    private Snapshot toSnapshot(
            ExperiencePost post,
            List<ExperiencePostQuestion> questions) {

        return new Snapshot(
                post.getCompanyName(),
                post.getCompanyDomain(),
                post.getPositionName(),
                post.getRecruitmentYear(),
                post.getTitle(),
                post.getExperienceType(),
                post.getExperiencedMonth(),
                post.getFormat(),
                post.getDurationMinutes(),
                post.getResult(),
                post.getContent(),
                post.getAdvice(),
                questions.stream()
                        .map(ExperiencePostQuestion::getQuestion)
                        .toList());
    }


    // Restore published content for editing
    private ExperiencePostForm toForm(
            Snapshot snapshot) {

        ExperiencePostForm form =
                new ExperiencePostForm();

        form.setCompanyName(
                snapshot.companyName());

        form.setCompanyDomain(
                snapshot.companyDomain());

        form.setPositionName(
                snapshot.positionName());

        form.setRecruitmentYear(
                snapshot.recruitmentYear());

        form.setTitle(snapshot.title());

        form.setExperienceType(
                snapshot.experienceType());

        if (snapshot.experiencedMonth() != null) {

            form.setExperiencedMonth(
                    YearMonth.from(
                            snapshot.experiencedMonth())
                            .toString());
        }

        form.setFormat(snapshot.format());

        form.setDurationMinutes(
                snapshot.durationMinutes());

        form.setResult(snapshot.result());

        form.setContent(snapshot.content());

        form.setAdvice(snapshot.advice());

        form.setQuestions(
                new ArrayList<>(
                    snapshot.questions().stream()
                        .map(question ->
                                questionForm(question, true))
                        .toList()));

        return form;
    }


    // Create an editable question without a private answer
    private ExperiencePostQuestionForm questionForm(
            String question,
            boolean selected) {

        ExperiencePostQuestionForm form =
                new ExperiencePostQuestionForm();

        form.setQuestion(question);

        form.setSelected(selected);

        return form;
    }


    // Persist only explicitly selected questions
    private void saveQuestions(
            ExperiencePost post,
            List<String> questions) {

        if (questions.isEmpty()) {
            return;
        }

        List<ExperiencePostQuestion> entities =
                new ArrayList<>();

        for (int i = 0; i < questions.size(); i++) {

            ExperiencePostQuestion question =
                    new ExperiencePostQuestion(post);

            question.setQuestion(questions.get(i));

            question.setSortOrder((i + 1) * 10);

            entities.add(question);
        }

        postQuestionRepository.saveAll(entities);

        postQuestionRepository.flush();
    }


    // Flush deletions before inserting replacement questions
    private void removeQuestions(
            List<ExperiencePostQuestion> questions) {

        if (!questions.isEmpty()) {

            postQuestionRepository.deleteAll(questions);

            postQuestionRepository.flush();
        }
    }


    // Normalize company names for candidate matching
    private String normalizeCompanyName(String value) {

        if (value == null) {

            throw new IllegalArgumentException(
                    "企業名を入力してください。");
        }

        String normalized = Normalizer.normalize(
                value,
                Normalizer.Form.NFKC)
                .replaceAll("(?U)\\s+", " ")
                .strip()
                .toLowerCase(Locale.ROOT);

        if (normalized.isBlank()
                || normalized.length() > 200) {

            throw new IllegalArgumentException(
                    "企業名を確認してください。");
        }

        return normalized;
    }


    // Normalize a hostname, not a full URL
    private String normalizeDomain(String value) {

        String domain = blankToNull(value);

        if (domain == null) {
            return null;
        }

        try {

            domain = IDN.toASCII(
                    domain,
                    IDN.USE_STD3_ASCII_RULES)
                    .toLowerCase(Locale.ROOT);

        } catch (IllegalArgumentException ex) {

            throw invalidDomain();
        }

        if (domain.endsWith(".")) {

            domain = domain.substring(
                    0, domain.length() - 1);
        }

        if (domain.startsWith("www.")
                && domain.substring(4).contains(".")) {

            domain = domain.substring(4);
        }

        if (domain.length() > 253) {
            throw invalidDomain();
        }

        String[] labels = domain.split("\\.", -1);

        if (labels.length < 2) {
            throw invalidDomain();
        }

        for (String label : labels) {

            if (!label.matches(
                    "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) {

                throw invalidDomain();
            }
        }

        // Reject numeric IP addresses and invalid final labels
        if (!labels[labels.length - 1]
                .matches("[a-z][a-z0-9-]*")) {

            throw invalidDomain();
        }

        return domain;
    }


    // Suggest a domain from the saved company website
    private String extractCompanyDomain(
            String websiteUrl) {

        if (blankToNull(websiteUrl) == null) {
            return null;
        }

        try {

            URI uri = URI.create(websiteUrl.strip());

            if (!"http".equalsIgnoreCase(uri.getScheme())
                    && !"https".equalsIgnoreCase(uri.getScheme())) {

                return null;
            }

            if (uri.getUserInfo() != null
                    || uri.getHost() == null) {

                return null;
            }

            return normalizeDomain(uri.getHost());

        } catch (IllegalArgumentException ex) {

            // Invalid website URLs are not copied into posts
            return null;
        }
    }


    private IllegalArgumentException invalidDomain() {

        return new IllegalArgumentException(
                "ドメイン名を正しく入力してください。");
    }


    private IllegalStateException stalePreview() {

        return new IllegalStateException(
                "共有内容が変更されました。もう一度確認してください。");
    }


    private String blankToNull(String value) {

        return value == null || value.isBlank()
                ? null
                : value.strip();
    }
}
