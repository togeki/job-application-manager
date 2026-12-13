package com.togeki.jobmanager.experience;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageService;
import com.togeki.jobmanager.user.CurrentUserService;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExperienceService {

    private final ExperienceRepository experienceRepository;
    private final ExperienceQuestionRepository questionRepository;
    private final ApplicationService applicationService;
    private final SelectionStageService stageService;
    private final CurrentUserService currentUserService;
    private final Validator validator;
    private final ExperiencePostService postService;

    public ExperienceService(
            ExperienceRepository experienceRepository,
            ExperienceQuestionRepository questionRepository,
            ApplicationService applicationService,
            SelectionStageService stageService,
            CurrentUserService currentUserService,
            Validator validator,
            ExperiencePostService postService) {

        this.experienceRepository = experienceRepository;
        this.questionRepository = questionRepository;
        this.applicationService = applicationService;
        this.stageService = stageService;
        this.currentUserService = currentUserService;
        this.validator = validator;
        this.postService = postService;
    }

    // Private question data prepared for the detail page
    public record QuestionView(
            String question,
            String answer) {
    }

    // Private experience data prepared within a transaction
    public record ExperienceView(
            Long id,
            Long selectionStageId,
            String selectionStageName,
            String selectionStageStatus,
            String title,
            String experienceType,
            LocalDate experiencedAt,
            String format,
            Integer durationMinutes,
            String content,
            String reflection,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<QuestionView> questions) {
    }

    // 1. List private experiences for an owned application
    @Transactional(readOnly = true)
    public List<ExperienceView> findByApplicationId(
            Long applicationId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        List<SelectionExperience> experiences =
                experienceRepository
                    .findByApplication_UserIdAndApplication_IdOrderByExperiencedAtDescCreatedAtDescIdDesc(
                            userId,
                            applicationId);

        if (experiences.isEmpty()) {
            return List.of();
        }

        List<Long> experienceIds = experiences.stream()
                .map(SelectionExperience::getId)
                .toList();

        // Load questions in a single scoped query
        List<ExperienceQuestion> questions =
                questionRepository
                    .findByExperience_Application_UserIdAndExperience_Application_IdAndExperience_IdInOrderBySortOrderAscIdAsc(
                            userId,
                            applicationId,
                            experienceIds);

        Map<Long, List<QuestionView>> questionsByExperience =
                new LinkedHashMap<>();

        for (ExperienceQuestion question : questions) {

            Long experienceId =
                    question.getExperience().getId();

            questionsByExperience
                    .computeIfAbsent(
                            experienceId,
                            key -> new ArrayList<>())
                    .add(toQuestionView(question));
        }

        return experiences.stream()
                .map(experience -> toView(
                        experience,
                        questionsByExperience.getOrDefault(
                                experience.getId(),
                                List.of())))
                .toList();
    }

    // 2. Find a private experience
    @Transactional(readOnly = true)
    public ExperienceView findById(
            Long applicationId,
            Long experienceId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        SelectionExperience experience =
                experienceRepository
                    .findByIdAndApplication_UserIdAndApplication_Id(
                            experienceId,
                            userId,
                            applicationId)
                    .orElseThrow(() ->
                            new NoSuchElementException(
                                    "Experience not found."));

        List<QuestionView> questions =
                findQuestions(
                        userId,
                        applicationId,
                        experienceId)
                    .stream()
                    .map(this::toQuestionView)
                    .toList();

        return toView(experience, questions);
    }

    // 3. Create a private experience and its questions
    @Transactional
    public Long create(
            Long applicationId,
            ExperienceForm form) {

        currentUserService.requireUserId();

        Application application =
                applicationService.findById(applicationId);

        validateForm(form);

        SelectionStage stage = findStage(
                applicationId,
                form.getSelectionStageId());

        List<QuestionView> questions =
                normalizeQuestions(form);

        SelectionExperience experience =
                new SelectionExperience();

        experience.setApplication(application);

        applyFields(experience, stage, form);

        experienceRepository.saveAndFlush(experience);

        saveQuestions(experience, questions);

        return experience.getId();
    }

    // 4. Update an owned experience and its questions
    @Transactional
    public void update(
            Long applicationId,
            Long experienceId,
            ExperienceForm form) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        SelectionExperience experience =
                findOwnedForUpdate(
                        applicationId,
                        experienceId,
                        userId);

        validateForm(form);

        SelectionStage stage = findStage(
                applicationId,
                form.getSelectionStageId());

        List<QuestionView> questions =
                normalizeQuestions(form);

        applyFields(experience, stage, form);

        // Replace the previous question list atomically
        deleteQuestions(
                userId,
                applicationId,
                experienceId);

        saveQuestions(experience, questions);

        experience.markUpdated();

        experienceRepository.saveAndFlush(experience);
    }


    // 5. Delete a private experience and its related records
    @Transactional
    public void delete(
            Long applicationId,
            Long experienceId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        SelectionExperience experience =
                findOwnedForUpdate(
                        applicationId,
                        experienceId,
                        userId);

        // Withdraw the published snapshot first
        // The withdrawal joins this transaction
        postService.withdraw(
                applicationId,
                experienceId);

        // Delete private questions before their parent
        deleteQuestions(
                userId,
                applicationId,
                experienceId);

        experienceRepository.delete(experience);

        experienceRepository.flush();
    }

    // Find and lock an experience owned by the current user
    private SelectionExperience findOwnedForUpdate(
            Long applicationId,
            Long experienceId,
            Long userId) {

        return experienceRepository
                .findOwnedForUpdate(
                        experienceId,
                        applicationId,
                        userId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Experience not found."));
    }

    // Verify that the selected stage belongs to this application
    private SelectionStage findStage(
            Long applicationId,
            Long selectionStageId) {

        if (selectionStageId == null) {
            return null;
        }

        try {

            return stageService.findById(
                    applicationId,
                    selectionStageId);

        } catch (NoSuchElementException ex) {

            throw new IllegalArgumentException(
                    "選択した選考ステップが正しくありません。",
                    ex);
        }
    }

    // Validate form data independently of the controller
    private void validateForm(ExperienceForm form) {

        if (form == null) {

            throw new IllegalArgumentException(
                    "入力内容を確認してください。");
        }

        var violations = validator.validate(form);

        if (!violations.isEmpty()) {

            throw new IllegalArgumentException(
                    violations.iterator()
                            .next()
                            .getMessage());
        }
    }

    // Apply validated experience fields
    private void applyFields(
            SelectionExperience experience,
            SelectionStage stage,
            ExperienceForm form) {

        String title = blankToNull(form.getTitle());

        // Reuse the existing stage name when no title is supplied
        if (title == null && stage != null) {

            title = stage.getStageName();
        }

        if (title == null || title.isBlank()) {

            throw new IllegalArgumentException(
                    "タイトルを入力してください。");
        }

        String experienceType =
                blankToNull(form.getExperienceType());

        experience.setSelectionStage(stage);
        experience.setTitle(title);

        experience.setExperienceType(
                experienceType == null
                        ? "OTHER"
                        : experienceType);

        experience.setExperiencedAt(
                form.getExperiencedAt());

        experience.setFormat(
                blankToNull(form.getFormat()));

        experience.setDurationMinutes(
                form.getDurationMinutes());

        experience.setContent(
                blankToNull(form.getContent()));

        experience.setReflection(
                blankToNull(form.getReflection()));
    }

    // Remove empty question rows and validate answers
    private List<QuestionView> normalizeQuestions(
            ExperienceForm form) {

        List<QuestionView> questions =
                new ArrayList<>();

        for (ExperienceQuestionForm questionForm
                : form.getQuestions()) {

            String question =
                    blankToNull(
                            questionForm.getQuestion());

            String answer =
                    blankToNull(
                            questionForm.getAnswer());

            // Ignore completely empty input rows
            if (question == null && answer == null) {
                continue;
            }

            if (question == null) {

                throw new IllegalArgumentException(
                        "回答に対応する質問を入力してください。");
            }

            questions.add(
                    new QuestionView(question, answer));
        }

        return questions;
    }

    // Save questions in their submitted order
    private void saveQuestions(
            SelectionExperience experience,
            List<QuestionView> questions) {

        if (questions.isEmpty()) {
            return;
        }

        List<ExperienceQuestion> entities =
                new ArrayList<>();

        for (int i = 0; i < questions.size(); i++) {

            QuestionView item = questions.get(i);

            ExperienceQuestion question =
                    new ExperienceQuestion();

            question.setExperience(experience);
            question.setQuestion(item.question());
            question.setAnswer(item.answer());
            question.setSortOrder((i + 1) * 10);

            entities.add(question);
        }

        questionRepository.saveAll(entities);
        questionRepository.flush();
    }

    // Find questions within the owner's application
    private List<ExperienceQuestion> findQuestions(
            Long userId,
            Long applicationId,
            Long experienceId) {

        return questionRepository
                .findByExperience_Application_UserIdAndExperience_Application_IdAndExperience_IdOrderBySortOrderAscIdAsc(
                        userId,
                        applicationId,
                        experienceId);
    }

    // Delete existing questions before inserting replacements
    private void deleteQuestions(
            Long userId,
            Long applicationId,
            Long experienceId) {

        List<ExperienceQuestion> questions =
                questionRepository.findQuestionsForUpdate(
                        userId,
                        applicationId,
                        experienceId);

        if (!questions.isEmpty()) {

            questionRepository.deleteAll(questions);

            // Flush deletions before reusing unique sort orders
            questionRepository.flush();
        }
    }

    // Convert a question entity to private view data
    private QuestionView toQuestionView(
            ExperienceQuestion question) {

        return new QuestionView(
                question.getQuestion(),
                question.getAnswer());
    }

    // Convert an experience entity within the transaction
    private ExperienceView toView(
            SelectionExperience experience,
            List<QuestionView> questions) {

        SelectionStage stage =
                experience.getSelectionStage();

        return new ExperienceView(
                experience.getId(),
                stage == null ? null : stage.getId(),
                stage == null ? null : stage.getStageName(),
                stage == null ? null : stage.getStatus(),
                experience.getTitle(),
                experience.getExperienceType(),
                experience.getExperiencedAt(),
                experience.getFormat(),
                experience.getDurationMinutes(),
                experience.getContent(),
                experience.getReflection(),
                experience.getCreatedAt(),
                experience.getUpdatedAt(),
                List.copyOf(questions));
    }

    private String blankToNull(String value) {

        return value == null || value.isBlank()
                ? null
                : value.strip();
    }
}
