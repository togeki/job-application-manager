package com.togeki.jobmanager.ownership;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationRepository;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.company.CompanyRepository;
import com.togeki.jobmanager.schedule.Schedule;
import com.togeki.jobmanager.schedule.ScheduleRepository;
import com.togeki.jobmanager.schedule.ScheduleService;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageRepository;
import com.togeki.jobmanager.todo.Todo;
import com.togeki.jobmanager.todo.TodoForm;
import com.togeki.jobmanager.todo.TodoRepository;
import com.togeki.jobmanager.todo.TodoService;
import com.togeki.jobmanager.user.CurrentUserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.togeki.jobmanager.application.ApplicationOverviewService;
import com.togeki.jobmanager.application.NextAction;
import com.togeki.jobmanager.todo.TodoController;

import org.springframework.ui.ExtendedModelMap;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.util.Map;

class ScheduleTodoOwnershipTest {

    private static final Long USER_ID = 1L;
    private static final Long OWN_APP_ID = 10L;
    private static final Long OTHER_APP_ID = 20L;

    private static final Long SCHEDULE_ID = 100L;
    private static final Long TODO_ID = 200L;
    private static final Long STAGE_ID = 300L;

    private static final LocalDateTime START_AT =
            LocalDateTime.of(2026, 12, 20, 10, 0);

    private ApplicationRepository applicationRepository;
    private ScheduleRepository scheduleRepository;
    private TodoRepository todoRepository;
    private SelectionStageRepository stageRepository;

    private ScheduleService scheduleService;
    private TodoService todoService;

    private Application ownApplication;
    private SelectionStage ownStage;
        
    private CurrentUserService currentUserService;
    private ApplicationService applicationService;

    @BeforeEach
    void setUp() {

        applicationRepository =
                mock(ApplicationRepository.class);

        CompanyRepository companyRepository =
                mock(CompanyRepository.class);

        scheduleRepository =
                mock(ScheduleRepository.class);

        todoRepository =
                mock(TodoRepository.class);

        stageRepository =
                mock(SelectionStageRepository.class);

        currentUserService =
                mock(CurrentUserService.class);

        when(currentUserService.requireUserId())
                .thenReturn(USER_ID);

        applicationService =
                new ApplicationService(
                        applicationRepository,
                        companyRepository,
                        currentUserService);

        scheduleService = new ScheduleService(
                scheduleRepository,
                applicationService,
                stageRepository,
                currentUserService);

        todoService = new TodoService(
                todoRepository,
                applicationService,
                stageRepository,
                currentUserService);

        ownApplication = new Application(USER_ID);

        ReflectionTestUtils.setField(
                ownApplication,
                "id",
                OWN_APP_ID);

        ownStage = new SelectionStage();

        ReflectionTestUtils.setField(
                ownStage,
                "id",
                STAGE_ID);

        ownStage.setApplication(ownApplication);
        ownStage.setStageName("一次面接");
        ownStage.setSortOrder(10);

        when(applicationRepository.findByIdAndUserId(
                OWN_APP_ID, USER_ID))
                .thenReturn(Optional.of(ownApplication));

        when(applicationRepository.findByIdAndUserId(
                OTHER_APP_ID, USER_ID))
                .thenReturn(Optional.empty());
    }

    private TodoForm createTodoForm(Long stageId) {

        TodoForm form = new TodoForm();

        form.setTitle("履歴書を提出する");
        form.setSelectionStageId(stageId);

        return form;
    }

    // Reject all individual schedule operations
    // on another user's application
    @Test
    void rejectsOtherUsersScheduleOperations() {

        assertAll(

            () -> assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.findByApplicationId(
                        OTHER_APP_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.findById(
                        OTHER_APP_ID, SCHEDULE_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.create(
                        OTHER_APP_ID,
                        null,
                        "一次面接",
                        "INTERVIEW",
                        START_AT,
                        null,
                        false,
                        null,
                        null)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.update(
                        OTHER_APP_ID,
                        SCHEDULE_ID,
                        null,
                        "最終面接",
                        "INTERVIEW",
                        START_AT,
                        null,
                        false,
                        null,
                        null)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.delete(
                        OTHER_APP_ID,
                        SCHEDULE_ID))
        );

        verifyNoInteractions(
                scheduleRepository,
                stageRepository);
    }

    // Reject all individual task operations
    // on another user's application
    @Test
    void rejectsOtherUsersTodoOperations() {

        TodoForm form = createTodoForm(null);

        assertAll(

            () -> assertThrows(
                NoSuchElementException.class,
                () -> todoService.findByApplicationId(
                        OTHER_APP_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> todoService.findById(
                        OTHER_APP_ID, TODO_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> todoService.create(
                        OTHER_APP_ID, form)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> todoService.update(
                        OTHER_APP_ID, TODO_ID, form)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> todoService.setCompleted(
                        OTHER_APP_ID, TODO_ID, true)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> todoService.delete(
                        OTHER_APP_ID, TODO_ID))
        );

        verifyNoInteractions(
                todoRepository,
                stageRepository);
    }

    // Reject a schedule outside the selected application
    @Test
    void rejectsScheduleFromDifferentApplication() {

        when(scheduleRepository.findByIdAndApplication_Id(
                SCHEDULE_ID, OWN_APP_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.findById(
                        OWN_APP_ID, SCHEDULE_ID));

        assertThrows(
                NoSuchElementException.class,
                () -> scheduleService.delete(
                        OWN_APP_ID, SCHEDULE_ID));

        verify(scheduleRepository, never())
                .delete(any(Schedule.class));
    }

    // Reject a task outside the selected application
    @Test
    void rejectsTodoFromDifferentApplication() {

        when(todoRepository.findByIdAndApplication_Id(
                TODO_ID, OWN_APP_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> todoService.findById(
                        OWN_APP_ID, TODO_ID));

        assertThrows(
                NoSuchElementException.class,
                () -> todoService.setCompleted(
                        OWN_APP_ID, TODO_ID, true));

        assertThrows(
                NoSuchElementException.class,
                () -> todoService.delete(
                        OWN_APP_ID, TODO_ID));

        verify(todoRepository, never())
                .save(any(Todo.class));

        verify(todoRepository, never())
                .delete(any(Todo.class));
    }

    // Reject linking a schedule to an unrelated stage
    @Test
    void rejectsInvalidScheduleStage() {

        when(stageRepository.findByIdAndApplication_Id(
                STAGE_ID, OWN_APP_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> scheduleService.create(
                        OWN_APP_ID,
                        STAGE_ID,
                        "一次面接",
                        "INTERVIEW",
                        START_AT,
                        null,
                        false,
                        null,
                        null));

        verify(scheduleRepository, never())
                .save(any(Schedule.class));
    }

    // Reject linking a task to an unrelated stage
    @Test
    void rejectsInvalidTodoStage() {

        when(stageRepository.findByIdAndApplication_Id(
                STAGE_ID, OWN_APP_ID))
                .thenReturn(Optional.empty());

        TodoForm form = createTodoForm(STAGE_ID);

        assertThrows(
                IllegalArgumentException.class,
                () -> todoService.create(
                        OWN_APP_ID, form));

        verify(todoRepository, never())
                .save(any(Todo.class));
    }

    // Allow creating a schedule with a valid owned stage
    @Test
    void allowsCreatingOwnSchedule() {

        when(stageRepository.findByIdAndApplication_Id(
                STAGE_ID, OWN_APP_ID))
                .thenReturn(Optional.of(ownStage));

        when(scheduleRepository.save(any(Schedule.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        Schedule schedule = scheduleService.create(
                OWN_APP_ID,
                STAGE_ID,
                "一次面接",
                "INTERVIEW",
                START_AT,
                null,
                false,
                null,
                null);

        assertSame(
                ownApplication,
                schedule.getApplication());

        assertSame(
                ownStage,
                schedule.getSelectionStage());

        assertEquals(
                "一次面接",
                schedule.getTitle());

        verify(scheduleRepository).save(schedule);
    }

    // Allow creating a task with a valid owned stage
    @Test
    void allowsCreatingOwnTodo() {

        when(stageRepository.findByIdAndApplication_Id(
                STAGE_ID, OWN_APP_ID))
                .thenReturn(Optional.of(ownStage));

        when(todoRepository.save(any(Todo.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        Todo todo = todoService.create(
                OWN_APP_ID,
                createTodoForm(STAGE_ID));

        assertSame(
                ownApplication,
                todo.getApplication());

        assertSame(
                ownStage,
                todo.getSelectionStage());

        assertEquals(
                "履歴書を提出する",
                todo.getTitle());

        verify(todoRepository).save(todo);
    }

    // Allow completing an owned task
    @Test
    void allowsCompletingOwnTodo() {

        Todo todo = new Todo();

        todo.setApplication(ownApplication);
        todo.setTitle("履歴書を提出する");
        todo.setCompleted(false);

        when(todoRepository.findByIdAndApplication_Id(
                TODO_ID, OWN_APP_ID))
                .thenReturn(Optional.of(todo));

        when(todoRepository.save(any(Todo.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        Todo result = todoService.setCompleted(
                OWN_APP_ID,
                TODO_ID,
                true);

        assertTrue(result.isCompleted());
        assertNotNull(result.getCompletedAt());

        verify(todoRepository).save(todo);
    }

    // Allow listing records within an owned application
    @Test
    void allowsListingOwnRecords() {

        Schedule schedule = new Schedule();
        Todo todo = new Todo();

        when(scheduleRepository
                .findByApplication_IdOrderByStartAtAscIdAsc(
                        OWN_APP_ID))
                .thenReturn(List.of(schedule));

        when(todoRepository
                .findByApplication_IdOrderByIdDesc(
                        OWN_APP_ID))
                .thenReturn(List.of(todo));

        assertEquals(
                List.of(schedule),
                scheduleService.findByApplicationId(
                        OWN_APP_ID));

        assertEquals(
                List.of(todo),
                todoService.findByApplicationId(
                        OWN_APP_ID));
    }

    // Verify that the workspace query uses the current user ID
    @Test
    void scopesWorkspaceTasksToCurrentUser() {

        Todo ownTodo = new Todo();

        ownTodo.setApplication(ownApplication);
        ownTodo.setTitle("My task");

        ReflectionTestUtils.setField(
                ownTodo, "id", TODO_ID);

        when(todoRepository
                .findByApplication_UserIdOrderByIdDesc(
                        USER_ID))
                .thenReturn(List.of(ownTodo));

        assertEquals(
                List.of(ownTodo),
                todoService.findAllForWorkspace());

        verify(todoRepository)
                .findByApplication_UserIdOrderByIdDesc(
                        USER_ID);

        // Switch the simulated authenticated user
        when(currentUserService.requireUserId())
                .thenReturn(2L);

        when(todoRepository
                .findByApplication_UserIdOrderByIdDesc(2L))
                .thenReturn(List.of());

        assertTrue(
                todoService.findAllForWorkspace().isEmpty());

        verify(todoRepository)
                .findByApplication_UserIdOrderByIdDesc(2L);
    }


    // Verify user-scoped calendar queries
    @Test
    void scopesCalendarQueriesToCurrentUser() {

        LocalDateTime end = START_AT.plusDays(7);

        when(scheduleRepository
                .findByApplication_UserIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtAscIdAsc(
                        USER_ID, START_AT, end))
                .thenReturn(List.of());

        when(todoRepository
                .findByApplication_UserIdAndDueAtGreaterThanEqualAndDueAtLessThanOrderByDueAtAscIdAsc(
                        USER_ID, START_AT, end))
                .thenReturn(List.of());

        assertTrue(
                scheduleService
                    .findByDateRange(START_AT, end)
                    .isEmpty());

        assertTrue(
                todoService
                    .findByDateRange(START_AT, end)
                    .isEmpty());

        verify(scheduleRepository)
                .findByApplication_UserIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtAscIdAsc(
                        USER_ID, START_AT, end);

        verify(todoRepository)
                .findByApplication_UserIdAndDueAtGreaterThanEqualAndDueAtLessThanOrderByDueAtAscIdAsc(
                        USER_ID, START_AT, end);
    }


    // Reject global queries without authentication
    @Test
    void rejectsUnauthenticatedGlobalQueries() {

        when(currentUserService.requireUserId())
                .thenThrow(
                    new AuthenticationCredentialsNotFoundException(
                            "Authentication required."));

        LocalDateTime end = START_AT.plusDays(7);

        ApplicationOverviewService overviewService =
                new ApplicationOverviewService(
                        scheduleRepository,
                        stageRepository,
                        todoRepository,
                        currentUserService);

        assertAll(

            () -> assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> todoService.findAllForWorkspace()),

            () -> assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> scheduleService.findByDateRange(
                        START_AT, end)),

            () -> assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> todoService.findByDateRange(
                        START_AT, end)),

            () -> assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> overviewService.findNextActions(
                        List.of(), START_AT))
        );

        verifyNoInteractions(
                scheduleRepository,
                todoRepository,
                stageRepository);
    }


    // Verify owner-scoped overview batch queries
    @Test
    void scopesOverviewQueriesToCurrentUser() {

        ApplicationOverviewService overviewService =
                new ApplicationOverviewService(
                        scheduleRepository,
                        stageRepository,
                        todoRepository,
                        currentUserService);

        List<Long> applicationIds =
                List.of(OWN_APP_ID);

        when(scheduleRepository
                .findByApplication_UserIdAndApplication_IdInOrderByStartAtAscIdAsc(
                        USER_ID, applicationIds))
                .thenReturn(List.of());

        when(stageRepository
                .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                        USER_ID, applicationIds))
                .thenReturn(List.of());

        when(todoRepository
                .findByApplication_UserIdAndApplication_IdInOrderByIdDesc(
                        USER_ID, applicationIds))
                .thenReturn(List.of());

        Map<Long, NextAction> result =
                overviewService.findNextActions(
                        List.of(ownApplication),
                        START_AT);

        assertEquals(1, result.size());

        assertTrue(
                result.containsKey(OWN_APP_ID));

        verify(scheduleRepository)
                .findByApplication_UserIdAndApplication_IdInOrderByStartAtAscIdAsc(
                        USER_ID, applicationIds);

        verify(stageRepository)
                .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                        USER_ID, applicationIds);

        verify(todoRepository)
                .findByApplication_UserIdAndApplication_IdInOrderByIdDesc(
                        USER_ID, applicationIds);
    }


    // Reject a mixed list containing another user's application
    @Test
    void rejectsForeignApplicationsInOverview() {

        Application foreignApplication =
                new Application(2L);

        ReflectionTestUtils.setField(
                foreignApplication,
                "id",
                OTHER_APP_ID);

        ApplicationOverviewService overviewService =
                new ApplicationOverviewService(
                        scheduleRepository,
                        stageRepository,
                        todoRepository,
                        currentUserService);

        assertThrows(
                NoSuchElementException.class,
                () -> overviewService.findNextActions(
                        List.of(
                            ownApplication,
                            foreignApplication),
                        START_AT));

        verifyNoInteractions(
                scheduleRepository,
                stageRepository,
                todoRepository);
    }


    // Verify selection-stage options in the task workspace
    @Test
    void scopesWorkspaceStageOptionsToCurrentUser() {

        when(applicationRepository
                .findByUserIdOrderByIdDesc(USER_ID))
                .thenReturn(List.of(ownApplication));

        when(todoRepository
                .findByApplication_UserIdOrderByIdDesc(
                        USER_ID))
                .thenReturn(List.of());

        when(stageRepository
                .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                        USER_ID,
                        List.of(OWN_APP_ID)))
                .thenReturn(List.of(ownStage));

        TodoController controller =
                new TodoController(
                        todoService,
                        applicationService,
                        stageRepository,
                        currentUserService);

        ExtendedModelMap model =
                new ExtendedModelMap();

        String view = controller.list(
                "open", model);

        assertEquals(
                "todos/list", view);

        assertEquals(
                List.of(ownApplication),
                model.get("workspaceApplications"));

        assertEquals(
                List.of(ownStage),
                model.get("workspaceStages"));

        verify(stageRepository)
                .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                        USER_ID,
                        List.of(OWN_APP_ID));
    }
}
