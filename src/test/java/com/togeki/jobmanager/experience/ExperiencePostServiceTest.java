package com.togeki.jobmanager.experience;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.company.Company;
import com.togeki.jobmanager.user.CurrentUserService;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExperiencePostServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long APPLICATION_ID = 10L;
    private static final Long EXPERIENCE_ID = 100L;

    private static ValidatorFactory validatorFactory;

    @Mock
    private ExperienceRepository experienceRepository;

    @Mock
    private ExperienceQuestionRepository privateQuestionRepository;

    @Mock
    private ExperiencePostRepository postRepository;

    @Mock
    private ExperiencePostQuestionRepository postQuestionRepository;

    @Mock
    private ApplicationService applicationService;

    @Mock
    private CurrentUserService currentUserService;

    private ExperiencePostService service;

    @BeforeAll
    static void initializeValidator() {

        validatorFactory =
                Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {

        validatorFactory.close();
    }

    @BeforeEach
    void setUp() {

        service = new ExperiencePostService(
                experienceRepository,
                privateQuestionRepository,
                postRepository,
                postQuestionRepository,
                applicationService,
                currentUserService,
                validatorFactory.getValidator());

        when(currentUserService.requireUserId())
                .thenReturn(USER_ID);
    }


    // 1. Do not copy private answers, notes or reflections
    @Test
    void createsDraftWithoutPrivateAnswersOrReflections() {

        Application application = ownedApplication();

        SelectionExperience experience =
                ownedExperience(application);

        mockOwnedRead(experience);

        ExperienceQuestion question =
                new ExperienceQuestion();

        question.setQuestion("PRIVATE_QUESTION");
        question.setAnswer("PRIVATE_ANSWER");

        when(privateQuestionRepository
                .findByExperience_Application_UserIdAndExperience_Application_IdAndExperience_IdOrderBySortOrderAscIdAsc(
                        USER_ID,
                        APPLICATION_ID,
                        EXPERIENCE_ID))
                .thenReturn(List.of(question));

        ExperiencePostForm draft =
                service.createDraft(
                        APPLICATION_ID,
                        EXPERIENCE_ID);

        assertEquals(
                "株式会社サンプル",
                draft.getCompanyName());

        assertEquals(
                "example.co.jp",
                draft.getCompanyDomain());

        assertEquals(
                "2026-12",
                draft.getExperiencedMonth());

        assertNull(draft.getContent());
        assertNull(draft.getAdvice());
        assertNull(draft.getResult());

        assertEquals(1, draft.getQuestions().size());

        assertEquals(
                "PRIVATE_QUESTION",
                draft.getQuestions().getFirst().getQuestion());

        assertFalse(
                draft.getQuestions().getFirst().isSelected());

        verify(postRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(postQuestionRepository);
    }


    // 2. Preparing a preview never writes to the database
    @Test
    void preparesPreviewWithSelectedQuestionsOnly() {

        mockOwnedRead(
                ownedExperience(ownedApplication()));

        ExperiencePostForm form = validForm();

        form.setQuestions(List.of(
                questionForm("共有する質問", true),
                questionForm("共有しない質問", false)));

        var preview = service.preparePreview(
                APPLICATION_ID,
                EXPERIENCE_ID,
                form);

        assertEquals(
                List.of("共有する質問"),
                preview.getSnapshot().questions());

        assertEquals(
                LocalDate.of(2026, 12, 1),
                preview.getSnapshot().experiencedMonth());

        assertEquals(
                "example.co.jp",
                preview.getSnapshot().companyDomain());

        assertFalse(preview.isUpdate());

        verify(postRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(postQuestionRepository);
    }


    // 3. Publication requires explicit confirmation
    @Test
    void rejectsPublicationWithoutConfirmation() {

        mockOwnedRead(
                ownedExperience(ownedApplication()));

        var preview = service.preparePreview(
                APPLICATION_ID,
                EXPERIENCE_ID,
                validForm());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.publish(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        preview,
                        false));

        verify(postRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(postQuestionRepository);
    }


    // 4. Publish only the confirmed snapshot
    @Test
    void publishesApprovedSnapshot() {

        SelectionExperience experience =
                ownedExperience(ownedApplication());

        mockOwnedRead(experience);
        mockOwnedWrite(experience);

        ExperiencePostForm form = validForm();

        form.setCompanyName("株式会社ＡＢＣ");

        form.setQuestions(List.of(
                questionForm("公開質問", true),
                questionForm("非公開質問", false)));

        var preview = service.preparePreview(
                APPLICATION_ID,
                EXPERIENCE_ID,
                form);

        // Changes to the original form must not change the preview
        form.setTitle("CHANGED_AFTER_PREVIEW");

        doAnswer(invocation -> {

            List<ExperiencePostQuestion> questions =
                    invocation.getArgument(0);

            assertEquals(1, questions.size());

            assertEquals(
                    "公開質問",
                    questions.getFirst().getQuestion());

            assertEquals(
                    10,
                    questions.getFirst().getSortOrder());

            return questions;

        }).when(postQuestionRepository)
                .saveAll(anyList());

        String publicId = service.publish(
                APPLICATION_ID,
                EXPERIENCE_ID,
                preview,
                true);

        assertNotNull(publicId);
        assertEquals(36, publicId.length());

        verify(postRepository)
                .saveAndFlush(argThat(post ->
                    post.getExperience() == experience
                    && publicId.equals(post.getPublicId())
                    && "株式会社abc".equals(
                        post.getCompanyNameNormalized())
                    && "一次面接".equals(post.getTitle())));

        verify(postQuestionRepository)
                .saveAll(anyList());

        verifyNoInteractions(privateQuestionRepository);
    }


    // 5. Editing a post uses the published snapshot
    @Test
    void editsExistingSnapshotInsteadOfPrivateContent() {

        SelectionExperience experience =
                ownedExperience(ownedApplication());

        mockOwnedRead(experience);

        ExperiencePost post =
                existingPost(experience);

        ExperiencePostQuestion publishedQuestion =
                new ExperiencePostQuestion(post);

        publishedQuestion.setQuestion("PUBLISHED_QUESTION");

        when(postRepository.findOwnedPost(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(post));

        when(postQuestionRepository.findOwnedQuestions(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(List.of(publishedQuestion));

        ExperiencePostForm draft =
                service.createDraft(
                        APPLICATION_ID,
                        EXPERIENCE_ID);

        assertEquals(
                "公開タイトル",
                draft.getTitle());

        assertEquals(
                "PUBLISHED_QUESTION",
                draft.getQuestions().getFirst().getQuestion());

        assertTrue(
                draft.getQuestions().getFirst().isSelected());

        verifyNoInteractions(privateQuestionRepository);
    }


    // 6. Update the existing post without changing its public ID
    @Test
    void updatesPublishedSnapshot() {

        SelectionExperience experience =
                ownedExperience(ownedApplication());

        mockOwnedRead(experience);
        mockOwnedWrite(experience);

        ExperiencePost post =
                existingPost(experience);

        String originalPublicId = post.getPublicId();

        ExperiencePostQuestion oldQuestion =
                new ExperiencePostQuestion(post);

        oldQuestion.setQuestion("OLD_QUESTION");
        oldQuestion.setSortOrder(10);

        when(postRepository.findOwnedPost(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(post));

        when(postRepository.findOwnedPostForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(post));

        when(postQuestionRepository.findOwnedQuestions(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(List.of(oldQuestion));

        when(postQuestionRepository.findOwnedQuestionsForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(List.of(oldQuestion));

        ExperiencePostForm form = validForm();

        form.setTitle("更新した共有タイトル");

        var preview = service.preparePreview(
                APPLICATION_ID,
                EXPERIENCE_ID,
                form);

        assertTrue(preview.isUpdate());

        String publicId = service.publish(
                APPLICATION_ID,
                EXPERIENCE_ID,
                preview,
                true);

        assertEquals(originalPublicId, publicId);

        assertEquals(
                "更新した共有タイトル",
                post.getTitle());

        InOrder order = inOrder(
                postQuestionRepository,
                postRepository);

        order.verify(postQuestionRepository)
                .deleteAll(List.of(oldQuestion));

        order.verify(postQuestionRepository).flush();

        order.verify(postRepository)
                .saveAndFlush(post);

        order.verify(postQuestionRepository)
                .saveAll(anyList());

        verifyNoInteractions(privateQuestionRepository);
    }


    // 7. Reject a preview when published content has changed
    @Test
    void rejectsStalePreview() {

        SelectionExperience experience =
                ownedExperience(ownedApplication());

        mockOwnedRead(experience);
        mockOwnedWrite(experience);

        ExperiencePost post =
                existingPost(experience);

        when(postRepository.findOwnedPost(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(post));

        when(postRepository.findOwnedPostForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(post));

        var preview = service.preparePreview(
                APPLICATION_ID,
                EXPERIENCE_ID,
                validForm());

        // Simulate a change made after preview generation
        post.setTitle("CHANGED_BY_ANOTHER_REQUEST");

        assertThrows(
                IllegalStateException.class,
                () -> service.publish(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        preview,
                        true));

        verify(postRepository, never())
                .saveAndFlush(any());

        verify(postQuestionRepository, never())
                .deleteAll(anyList());
    }


    // 8. Withdrawal deletes only published data
    @Test
    void withdrawsPostWithoutDeletingPrivateExperience() {

        SelectionExperience experience =
                ownedExperience(ownedApplication());

        mockOwnedWrite(experience);

        ExperiencePost post =
                existingPost(experience);

        ExperiencePostQuestion question =
                new ExperiencePostQuestion(post);

        when(postRepository.findOwnedPostForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(post));

        when(postQuestionRepository.findOwnedQuestionsForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(List.of(question));

        service.withdraw(
                APPLICATION_ID,
                EXPERIENCE_ID);

        InOrder order = inOrder(
                postQuestionRepository,
                postRepository);

        order.verify(postQuestionRepository)
                .deleteAll(List.of(question));

        order.verify(postQuestionRepository).flush();

        order.verify(postRepository).delete(post);

        order.verify(postRepository).flush();

        verify(experienceRepository, never())
                .delete(any(SelectionExperience.class));

        verifyNoInteractions(privateQuestionRepository);
    }


    // 9. Reject access to another user's private experience
    @Test
    void rejectsForeignExperienceSharing() {

        ownedApplication();

        when(experienceRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                        EXPERIENCE_ID,
                        USER_ID,
                        APPLICATION_ID))
                .thenReturn(Optional.empty());

        when(experienceRepository.findOwnedForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> service.createDraft(
                        APPLICATION_ID,
                        EXPERIENCE_ID));

        assertThrows(
                NoSuchElementException.class,
                () -> service.preparePreview(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        validForm()));

        assertThrows(
                NoSuchElementException.class,
                () -> service.withdraw(
                        APPLICATION_ID,
                        EXPERIENCE_ID));

        verifyNoInteractions(
                postRepository,
                postQuestionRepository,
                privateQuestionRepository);
    }


    // 10. Reject invalid or empty sharing content
    @Test
    void rejectsInvalidSharingContent() {

        mockOwnedRead(
                ownedExperience(ownedApplication()));

        ExperiencePostForm invalidDomain = validForm();

        invalidDomain.setCompanyDomain(
                "https://example.co.jp/private");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.preparePreview(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        invalidDomain));

        ExperiencePostForm invalidMonth = validForm();

        invalidMonth.setExperiencedMonth(
                "2026-12-13");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.preparePreview(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        invalidMonth));

        ExperiencePostForm empty = validForm();

        empty.setQuestions(List.of());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.preparePreview(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        empty));

        ExperiencePostForm emptyQuestion = validForm();

        emptyQuestion.setQuestions(List.of(
                questionForm("", true)));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.preparePreview(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        emptyQuestion));

        verifyNoInteractions(
                postRepository,
                postQuestionRepository);
    }


    // Test fixture helpers

    private Application ownedApplication() {

        Company company = new Company(USER_ID);

        company.setName("株式会社サンプル");

        company.setWebsiteUrl(
                "https://www.example.co.jp/recruit?ref=test");

        Application application =
                new Application(USER_ID);

        application.setCompany(company);

        application.setPositionName("SE");

        application.setRecruitmentYear((short) 2027);

        when(applicationService.findById(APPLICATION_ID))
                .thenReturn(application);

        return application;
    }

    private SelectionExperience ownedExperience(
            Application application) {

        SelectionExperience experience =
                new SelectionExperience();

        experience.setApplication(application);

        experience.setTitle("一次面接");

        experience.setExperienceType("INTERVIEW");

        experience.setExperiencedAt(
                LocalDate.of(2026, 12, 13));

        experience.setFormat("ONLINE");

        experience.setDurationMinutes(30);

        experience.setContent("PRIVATE_CONTENT");

        experience.setReflection("PRIVATE_REFLECTION");

        return experience;
    }

    private void mockOwnedRead(
            SelectionExperience experience) {

        when(experienceRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                        EXPERIENCE_ID,
                        USER_ID,
                        APPLICATION_ID))
                .thenReturn(Optional.of(experience));
    }

    private void mockOwnedWrite(
            SelectionExperience experience) {

        when(experienceRepository.findOwnedForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(experience));
    }

    private ExperiencePost existingPost(
            SelectionExperience experience) {

        ExperiencePost post =
                new ExperiencePost(experience);

        post.setCompanyName("株式会社サンプル");

        post.setCompanyNameNormalized("株式会社サンプル");

        post.setTitle("公開タイトル");

        post.setExperienceType("INTERVIEW");

        return post;
    }

    private ExperiencePostForm validForm() {

        ExperiencePostForm form =
                new ExperiencePostForm();

        form.setCompanyName("株式会社サンプル");

        form.setCompanyDomain("WWW.EXAMPLE.CO.JP");

        form.setTitle("一次面接");

        form.setExperienceType("INTERVIEW");

        form.setExperiencedMonth("2026-12");

        form.setQuestions(List.of(
                questionForm("志望動機", true)));

        return form;
    }

    private ExperiencePostQuestionForm questionForm(
            String question,
            boolean selected) {

        ExperiencePostQuestionForm form =
                new ExperiencePostQuestionForm();

        form.setQuestion(question);

        form.setSelected(selected);

        return form;
    }
}
