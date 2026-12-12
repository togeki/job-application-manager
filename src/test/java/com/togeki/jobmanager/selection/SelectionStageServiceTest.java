package com.togeki.jobmanager.selection;

import java.util.List;
import java.util.Optional;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationRepository;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.company.CompanyRepository;
import com.togeki.jobmanager.user.CurrentUserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SelectionStageServiceTest {

    private static final Long CURRENT_USER_ID = 1L;
    private static final Long OWN_APPLICATION_ID = 10L;
    private static final Long OTHER_APPLICATION_ID = 20L;
    private static final Long STAGE_ID = 100L;

    private ApplicationRepository applicationRepository;
    private SelectionStageRepository stageRepository;

    private SelectionStageService stageService;

    private Application ownApplication;
    private SelectionStage ownStage;

    @BeforeEach
    void setUp() {

        applicationRepository =
                mock(ApplicationRepository.class);

        CompanyRepository companyRepository =
                mock(CompanyRepository.class);

        stageRepository =
                mock(SelectionStageRepository.class);

        CurrentUserService currentUserService =
                mock(CurrentUserService.class);

        when(currentUserService.requireUserId())
                .thenReturn(CURRENT_USER_ID);

        // Use the real application ownership logic
        ApplicationService applicationService =
                new ApplicationService(
                        applicationRepository,
                        companyRepository,
                        currentUserService);

        stageService = new SelectionStageService(
                stageRepository,
                applicationService);

        // Prepare an application owned by the current user
        ownApplication =
                new Application(CURRENT_USER_ID);

        ReflectionTestUtils.setField(
                ownApplication,
                "id",
                OWN_APPLICATION_ID);

        ownStage = new SelectionStage();

        ReflectionTestUtils.setField(
                ownStage,
                "id",
                STAGE_ID);

        ownStage.setApplication(ownApplication);
        ownStage.setStageName("一次面接");
        ownStage.setSortOrder(10);
        ownStage.setStatus("PENDING");
    }

    // Reject all stage operations for another user's application
    @Test
    void rejectsOperationsOnAnotherUsersApplication() {

        when(applicationRepository.findByIdAndUserId(
                OTHER_APPLICATION_ID,
                CURRENT_USER_ID))
                .thenReturn(Optional.empty());

        assertAll(

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.findByApplicationId(
                        OTHER_APPLICATION_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.findById(
                        OTHER_APPLICATION_ID,
                        STAGE_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.create(
                        OTHER_APPLICATION_ID,
                        "一次面接",
                        10,
                        "PENDING",
                        null,
                        null)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.update(
                        OTHER_APPLICATION_ID,
                        STAGE_ID,
                        "最終面接",
                        10,
                        "PASSED",
                        null,
                        null)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.delete(
                        OTHER_APPLICATION_ID,
                        STAGE_ID)),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.reorder(
                        OTHER_APPLICATION_ID,
                        List.of(STAGE_ID))),

            () -> assertThrows(
                NoSuchElementException.class,
                () -> stageService.insertBefore(
                        OTHER_APPLICATION_ID,
                        STAGE_ID,
                        200L))
        );

        // No stage query or modification should occur
        verifyNoInteractions(stageRepository);

        verify(applicationRepository, times(7))
                .findByIdAndUserId(
                        OTHER_APPLICATION_ID,
                        CURRENT_USER_ID);
    }

    // Allow reading stages owned by the current user
    @Test
    void allowsListingOwnStages() {

        when(applicationRepository.findByIdAndUserId(
                OWN_APPLICATION_ID,
                CURRENT_USER_ID))
                .thenReturn(Optional.of(ownApplication));

        when(stageRepository
                .findByApplication_IdOrderBySortOrderAscIdAsc(
                        OWN_APPLICATION_ID))
                .thenReturn(List.of(ownStage));

        List<SelectionStage> result =
                stageService.findByApplicationId(
                        OWN_APPLICATION_ID);

        assertEquals(1, result.size());
        assertSame(ownStage, result.getFirst());
    }

    // Allow reading an individual stage
    @Test
    void allowsReadingOwnStage() {

        when(applicationRepository.findByIdAndUserId(
                OWN_APPLICATION_ID,
                CURRENT_USER_ID))
                .thenReturn(Optional.of(ownApplication));

        when(stageRepository.findByIdAndApplication_Id(
                STAGE_ID,
                OWN_APPLICATION_ID))
                .thenReturn(Optional.of(ownStage));

        SelectionStage result =
                stageService.findById(
                        OWN_APPLICATION_ID,
                        STAGE_ID);

        assertSame(ownStage, result);
    }

    // Reject a stage that does not belong to the selected application
    @Test
    void rejectsStageFromDifferentApplication() {

        when(applicationRepository.findByIdAndUserId(
                OWN_APPLICATION_ID,
                CURRENT_USER_ID))
                .thenReturn(Optional.of(ownApplication));

        when(stageRepository.findByIdAndApplication_Id(
                999L,
                OWN_APPLICATION_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> stageService.findById(
                        OWN_APPLICATION_ID,
                        999L));

        verify(stageRepository, never())
                .save(any(SelectionStage.class));
    }

    // Allow creating a stage for an owned application
    @Test
    void allowsCreatingOwnStage() {

        when(applicationRepository.findByIdAndUserId(
                OWN_APPLICATION_ID,
                CURRENT_USER_ID))
                .thenReturn(Optional.of(ownApplication));

        when(stageRepository
                .existsByApplication_IdAndSortOrder(
                        OWN_APPLICATION_ID, 10))
                .thenReturn(false);

        when(stageRepository.save(any(SelectionStage.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        SelectionStage result = stageService.create(
                OWN_APPLICATION_ID,
                "一次面接",
                10,
                "PENDING",
                null,
                null);

        assertSame(
                ownApplication,
                result.getApplication());

        assertEquals(
                "一次面接",
                result.getStageName());

        assertEquals(
                "PENDING",
                result.getStatus());

        verify(stageRepository).save(result);
    }
}
