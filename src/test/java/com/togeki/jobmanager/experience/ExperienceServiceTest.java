package com.togeki.jobmanager.experience;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageService;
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

import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExperienceServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long APPLICATION_ID = 10L;
    private static final Long EXPERIENCE_ID = 100L;

    private static ValidatorFactory validatorFactory;

    @Mock
    private ExperienceRepository experienceRepository;

    @Mock
    private ExperienceQuestionRepository questionRepository;

    @Mock
    private ApplicationService applicationService;

    @Mock
    private SelectionStageService stageService;

    @Mock
    private CurrentUserService currentUserService;
    
    @Mock
    private ExperiencePostService postService;

    private ExperienceService service;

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

        service = new ExperienceService(
                experienceRepository,
                questionRepository,
                applicationService,
                stageService,
                currentUserService,
                validatorFactory.getValidator(),
                postService);

        when(currentUserService.requireUserId())
                .thenReturn(USER_ID);
    }

    // 1. Reject access to another user's application
    @Test
    void rejectsForeignApplication() {

        when(applicationService.findById(APPLICATION_ID))
                .thenThrow(NoSuchElementException.class);

        assertThrows(
                NoSuchElementException.class,
                () -> service.findByApplicationId(
                        APPLICATION_ID));

        verifyNoInteractions(
                experienceRepository,
                questionRepository);
    }

    // 2. Reject an experience outside the owned application
    @Test
    void rejectsForeignExperienceRead() {

        ownedApplication();

        when(experienceRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                        EXPERIENCE_ID,
                        USER_ID,
                        APPLICATION_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> service.findById(
                        APPLICATION_ID,
                        EXPERIENCE_ID));

        verifyNoInteractions(questionRepository);
    }

    // 3. Reject updates to a foreign experience
    @Test
    void rejectsForeignExperienceUpdate() {

        ownedApplication();

        when(experienceRepository.findOwnedForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> service.update(
                        APPLICATION_ID,
                        EXPERIENCE_ID,
                        validForm()));

        verifyNoInteractions(questionRepository);

        verify(experienceRepository, never())
                .saveAndFlush(any());
    }

    // 4. Reject deletion of a foreign experience
    @Test
    void rejectsForeignExperienceDelete() {

        ownedApplication();

        when(experienceRepository.findOwnedForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> service.delete(
                        APPLICATION_ID,
                        EXPERIENCE_ID));

        verifyNoInteractions(questionRepository);

        verify(experienceRepository, never())
                .delete(any(SelectionExperience.class));
    }

    // 5. Reject a stage outside the current application
    @Test
    void rejectsInvalidStageAssociation() {

        ownedApplication();

        ExperienceForm form = validForm();

        form.setSelectionStageId(999L);

        when(stageService.findById(
                APPLICATION_ID,
                999L))
                .thenThrow(NoSuchElementException.class);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        APPLICATION_ID,
                        form));

        verifyNoInteractions(
                experienceRepository,
                questionRepository);
    }

    // 6. Reuse the selected stage name and ignore empty rows
    @Test
    void createsExperienceWithQuestions() {

        Application application = ownedApplication();

        SelectionStage stage = new SelectionStage();

        stage.setStageName("一次面接");

        when(stageService.findById(
                APPLICATION_ID,
                20L))
                .thenReturn(stage);

        ExperienceForm form = new ExperienceForm();

        form.setSelectionStageId(20L);

        form.setQuestions(List.of(
                question("来日理由", "ITを学ぶため"),
                question("", ""),
                question("志望動機", "")));

        when(experienceRepository.saveAndFlush(
                any(SelectionExperience.class)))
                .thenAnswer(invocation -> {

                    SelectionExperience experience =
                            invocation.getArgument(0);

                    assertSame(
                            application,
                            experience.getApplication());

                    assertSame(
                            stage,
                            experience.getSelectionStage());

                    assertEquals(
                            "一次面接",
                            experience.getTitle());

                    ReflectionTestUtils.setField(
                            experience,
                            "id",
                            EXPERIENCE_ID);

                    return experience;
                });

        when(questionRepository.saveAll(anyList()))
                .thenAnswer(invocation -> {

                    List<ExperienceQuestion> questions =
                            invocation.getArgument(0);

                    assertEquals(2, questions.size());

                    assertEquals(
                            "来日理由",
                            questions.get(0).getQuestion());

                    assertEquals(
                            "ITを学ぶため",
                            questions.get(0).getAnswer());

                    assertEquals(
                            10,
                            questions.get(0).getSortOrder());

                    assertEquals(
                            "志望動機",
                            questions.get(1).getQuestion());

                    assertNull(
                            questions.get(1).getAnswer());

                    assertEquals(
                            20,
                            questions.get(1).getSortOrder());

                    return questions;
                });

        assertEquals(
                EXPERIENCE_ID,
                service.create(APPLICATION_ID, form));

        verify(questionRepository).saveAll(anyList());

        verify(questionRepository).flush();
    }

    // 7. Reject an answer without a question
    @Test
    void rejectsAnswerWithoutQuestion() {

        ownedApplication();

        ExperienceForm form = validForm();

        form.setQuestions(List.of(
                question("", "回答のみ")));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        APPLICATION_ID,
                        form));

        verifyNoInteractions(
                experienceRepository,
                questionRepository);
    }

    // 8. Reject an invalid experience duration
    @Test
    void rejectsInvalidDuration() {

        ownedApplication();

        ExperienceForm form = validForm();

        form.setDurationMinutes(0);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        APPLICATION_ID,
                        form));

        verifyNoInteractions(
                experienceRepository,
                questionRepository);
    }

    // 9. Replace questions in the correct operation order
    @Test
    void updatesQuestionsAfterDeletingOldRows() {

        ownedApplication();

        SelectionExperience experience =
                ownedExperience();

        ExperienceQuestion oldQuestion =
                new ExperienceQuestion();

        oldQuestion.setExperience(experience);
        oldQuestion.setQuestion("古い質問");
        oldQuestion.setSortOrder(10);

        when(experienceRepository.findOwnedForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(experience));

        when(questionRepository
                .findQuestionsForUpdate(
                        USER_ID,
                        APPLICATION_ID,
                        EXPERIENCE_ID))
                .thenReturn(List.of(oldQuestion));

        ExperienceForm form = validForm();

        form.setQuestions(List.of(
                question("新しい質問", null)));

        service.update(
                APPLICATION_ID,
                EXPERIENCE_ID,
                form);

        InOrder order = inOrder(
                questionRepository,
                experienceRepository);

        order.verify(questionRepository)
                .deleteAll(List.of(oldQuestion));

        order.verify(questionRepository).flush();

        order.verify(questionRepository)
                .saveAll(anyList());

        order.verify(questionRepository).flush();

        order.verify(experienceRepository)
                .saveAndFlush(experience);
    }

    // 10. Delete child records before the parent
    @Test
    void deletesQuestionsBeforeExperience() {

        ownedApplication();

        SelectionExperience experience =
                ownedExperience();

        ExperienceQuestion question =
                new ExperienceQuestion();

        question.setExperience(experience);

        when(experienceRepository.findOwnedForUpdate(
                EXPERIENCE_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(experience));

        when(questionRepository
                .findQuestionsForUpdate(
                        USER_ID,
                        APPLICATION_ID,
                        EXPERIENCE_ID))
                .thenReturn(List.of(question));

        service.delete(
                APPLICATION_ID,
                EXPERIENCE_ID);

        InOrder order = inOrder(
                postService,
                questionRepository,
                experienceRepository);

        order.verify(postService)
                .withdraw(
                        APPLICATION_ID,
                        EXPERIENCE_ID);

        order.verify(questionRepository)
                .deleteAll(List.of(question));

        order.verify(questionRepository).flush();

        order.verify(experienceRepository)
                .delete(experience);

        order.verify(experienceRepository).flush();
    }

    // Test fixture helpers
    private Application ownedApplication() {

        Application application =
                new Application(USER_ID);

        when(applicationService.findById(APPLICATION_ID))
                .thenReturn(application);

        return application;
    }

    private SelectionExperience ownedExperience() {

        SelectionExperience experience =
                new SelectionExperience();

        ReflectionTestUtils.setField(
                experience,
                "id",
                EXPERIENCE_ID);

        experience.setTitle("一次面接");

        return experience;
    }

    private ExperienceForm validForm() {

        ExperienceForm form = new ExperienceForm();

        form.setTitle("一次面接");

        form.setExperienceType("INTERVIEW");

        return form;
    }

    private ExperienceQuestionForm question(
            String question,
            String answer) {

        ExperienceQuestionForm form =
                new ExperienceQuestionForm();

        form.setQuestion(question);
        form.setAnswer(answer);

        return form;
    }
}
