package com.togeki.jobmanager.export;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import java.nio.charset.StandardCharsets;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationListFilter;
import com.togeki.jobmanager.application.ApplicationService;

import com.togeki.jobmanager.schedule.Schedule;
import com.togeki.jobmanager.schedule.ScheduleRepository;

import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageRepository;

import com.togeki.jobmanager.todo.Todo;
import com.togeki.jobmanager.todo.TodoRepository;

import com.togeki.jobmanager.user.CurrentUserService;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DataExportService {

    private static final ZoneId JAPAN_ZONE =
            ZoneId.of("Asia/Tokyo");

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm");

    private static final Set<String> CLOSED_APPLICATIONS =
            Set.of("REJECTED", "WITHDRAWN");

    private static final Set<String> CLOSED_STAGES =
            Set.of("PASSED", "FAILED", "SKIPPED");

    private final CurrentUserService currentUserService;
    private final ApplicationService applicationService;
    private final SelectionStageRepository stageRepository;
    private final ScheduleRepository scheduleRepository;
    private final TodoRepository todoRepository;
    private final JdbcTemplate jdbc;

    public DataExportService(
            CurrentUserService currentUserService,
            ApplicationService applicationService,
            SelectionStageRepository stageRepository,
            ScheduleRepository scheduleRepository,
            TodoRepository todoRepository,
            JdbcTemplate jdbc) {

        this.currentUserService = currentUserService;
        this.applicationService = applicationService;
        this.stageRepository = stageRepository;
        this.scheduleRepository = scheduleRepository;
        this.todoRepository = todoRepository;
        this.jdbc = jdbc;
    }


    // 1. Export the filtered application list
    @Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ)
    public byte[] exportApplications(
            String keyword,
            String status) {

        Long userId =
                currentUserService.requireUserId();

        List<Application> applications =
                ApplicationListFilter.apply(
                    applicationService.findAll(),
                    keyword,
                    status);

        CsvWriter csv =
                new CsvWriter(
                    new CsvWriter.Budget());

        csv.row(
                "企業名",
                "業種",
                "企業URL",
                "応募職種",
                "卒業年度",
                "求人URL",
                "応募状況",
                "応募日",
                "選考段階",
                "次回予定",
                "未完了タスク数",
                "登録日時",
                "更新日時");

        // Return a valid header-only CSV when no records match
        if (applications.isEmpty()) {

            return csv.toByteArray();
        }

        List<Long> applicationIds =
                applications.stream()
                    .map(Application::getId)
                    .toList();

        Map<Long, List<SelectionStage>> stages =
                stageRepository
                    .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                        userId,
                        applicationIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                        stage -> stage.getApplication().getId()));

        Map<Long, List<Schedule>> schedules =
                scheduleRepository
                    .findByApplication_UserIdAndApplication_IdInOrderByStartAtAscIdAsc(
                        userId,
                        applicationIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                        schedule -> schedule.getApplication().getId()));

        Map<Long, List<Todo>> todos =
                todoRepository
                    .findByApplication_UserIdAndApplication_IdInOrderByIdDesc(
                        userId,
                        applicationIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                        todo -> todo.getApplication().getId()));

        Map<String, String> statusOptions =
                ApplicationListFilter.statusOptions();

        LocalDateTime now =
                LocalDateTime.now(JAPAN_ZONE);

        for (Application application : applications) {

            Long id = application.getId();

            var company =
                    application.getCompany();

            boolean closed =
                    CLOSED_APPLICATIONS.contains(
                        application.getStatus());

            List<SelectionStage> ownedStages =
                    stages.getOrDefault(id, List.of());

            String currentStage =
                    closed
                        ? ""
                        : resolveCurrentStage(ownedStages);

            String nextSchedule =
                    closed
                        ? ""
                        : resolveNextSchedule(
                            schedules.getOrDefault(id, List.of()),
                            ownedStages,
                            now);

            long openTasks =
                    todos.getOrDefault(id, List.of())
                        .stream()
                        .filter(todo -> !todo.isCompleted())
                        .count();

            csv.row(
                    company.getName(),
                    company.getIndustry(),
                    company.getWebsiteUrl(),
                    application.getPositionName(),
                    application.getRecruitmentYear(),
                    application.getJobPostingUrl(),
                    statusOptions.getOrDefault(
                        application.getStatus(),
                        application.getStatus()),
                    application.getAppliedAt(),
                    currentStage,
                    nextSchedule,
                    openTasks,
                    formatTimestamp(application.getCreatedAt()),
                    formatTimestamp(application.getUpdatedAt()));
        }

        return csv.toByteArray();
    }


    private String resolveCurrentStage(
            List<SelectionStage> stages) {

        // Keep the existing selection stage order
        for (String status : List.of(
                "WAITING_RESULT",
                "IN_PROGRESS",
                "PENDING")) {

            for (SelectionStage stage : stages) {

                if (status.equals(stage.getStatus())) {

                    return stage.getStageName();
                }
            }
        }

        return "";
    }


    private String resolveNextSchedule(
            List<Schedule> schedules,
            List<SelectionStage> ownedStages,
            LocalDateTime now) {

        Map<Long, SelectionStage> stagesById =
                ownedStages.stream()
                    .collect(Collectors.toMap(
                        SelectionStage::getId,
                        stage -> stage));

        return schedules.stream()

                .filter(schedule -> {

                    // Ignore inconsistent or closed stage links
                    if (schedule.getSelectionStage() == null) {

                        return true;
                    }

                    SelectionStage stage =
                            stagesById.get(
                                schedule.getSelectionStage().getId());

                    return stage != null
                            && !CLOSED_STAGES.contains(
                                stage.getStatus());
                })

                .filter(schedule -> {

                    if (schedule.isDateOnly()) {

                        return !schedule.getStartAt()
                            .toLocalDate()
                            .isBefore(now.toLocalDate());
                    }

                    return !schedule.getStartAt().isBefore(now);
                })

                .min(Comparator
                    .comparing((Schedule schedule) ->
                        schedule.isDateOnly()
                            ? schedule.getStartAt()
                                .toLocalDate()
                                .atTime(LocalTime.MAX)
                            : schedule.getStartAt())
                    .thenComparing(Schedule::getId))

                .map(schedule -> {

                    String date =
                            schedule.getStartAt().format(
                                schedule.isDateOnly()
                                    ? DATE_FORMAT
                                    : DATE_TIME_FORMAT);

                    return date
                            + (schedule.isDateOnly()
                                ? "（時間未定） "
                                : " ")
                            + schedule.getTitle();
                })

                .orElse("");
    }


    private String formatTimestamp(LocalDateTime value) {

        return value == null
                ? ""
                : value.format(DATE_TIME_FORMAT);
    }


    // 2. Export all private business records as a ZIP archive
    @Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ)
    public byte[] exportAccount() {

        Long userId =
                currentUserService.requireUserId();

        CsvWriter.Budget budget =
                new CsvWriter.Budget();

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        try (ZipOutputStream zip =
                new ZipOutputStream(
                    output,
                    StandardCharsets.UTF_8)) {

            exportCompanies(zip, budget, userId);
            exportApplicationRecords(zip, budget, userId);
            exportStages(zip, budget, userId);
            exportSchedules(zip, budget, userId);
            exportTodos(zip, budget, userId);
            exportExperiences(zip, budget, userId);
            exportQuestions(zip, budget, userId);
            exportNotes(zip, budget, userId);
            exportAttachmentMetadata(zip, budget, userId);

        } catch (IOException ex) {

            throw new UncheckedIOException(
                    "Failed to create account export.",
                    ex);
        }

        return output.toByteArray();
    }


    // Write one fixed, owner-scoped query as a CSV entry
    private void writeCsvEntry(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId,
            String filename,
            String sql,
            String... headers)
            throws IOException {

        CsvWriter csv = new CsvWriter(budget);

        csv.row((Object[]) headers);

        jdbc.query(
                sql,

                (RowCallbackHandler) result -> {

                    Object[] row =
                            new Object[headers.length];

                    for (int index = 0;
                            index < headers.length;
                            index++) {

                        row[index] =
                                result.getString(index + 1);
                    }

                    csv.row(row);
                },

                userId);

        zip.putNextEntry(
                new ZipEntry(filename));

        zip.write(csv.toByteArray());

        zip.closeEntry();
    }


    // 3. Export companies, including unapplied companies
    private void exportCompanies(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "companies.csv",

                """
                SELECT
                    c.id,
                    c.name,
                    c.industry,
                    c.website_url,
                    c.created_at,
                    c.updated_at
                FROM companies c
                WHERE c.user_id = ?
                ORDER BY c.id
                """,

                "企業ID",
                "企業名",
                "業種",
                "企業URL",
                "登録日時",
                "更新日時");
    }


    // 4. Export application records
    private void exportApplicationRecords(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "applications.csv",

                """
                SELECT
                    a.id,
                    a.company_id,
                    c.name,
                    a.position_name,
                    a.recruitment_year,
                    a.job_posting_url,
                    a.status,
                    a.applied_at,
                    a.created_at,
                    a.updated_at
                FROM applications a
                JOIN companies c
                    ON c.id = a.company_id
                   AND c.user_id = a.user_id
                WHERE a.user_id = ?
                ORDER BY a.id
                """,

                "応募ID",
                "企業ID",
                "企業名",
                "応募職種",
                "卒業年度",
                "求人URL",
                "応募状況コード",
                "応募日",
                "登録日時",
                "更新日時");
    }


    // 5. Export selection stages
    private void exportStages(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "selection_stages.csv",

                """
                SELECT
                    s.id,
                    s.application_id,
                    s.stage_name,
                    s.sort_order,
                    s.status,
                    s.result_at,
                    s.remarks
                FROM selection_stages s
                JOIN applications a
                    ON a.id = s.application_id
                WHERE a.user_id = ?
                ORDER BY s.application_id,
                         s.sort_order,
                         s.id
                """,

                "選考ID",
                "応募ID",
                "選考名",
                "表示順",
                "選考状況コード",
                "結果確定日時",
                "備考");
    }


    // 6. Export scheduled events
    private void exportSchedules(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "schedules.csv",

                """
                SELECT
                    s.id,
                    s.application_id,
                    st.id,
                    s.title,
                    s.event_type,
                    s.start_at,
                    s.end_at,
                    s.is_date_only,
                    s.meeting_url,
                    s.location,
                    s.created_at
                FROM schedules s
                JOIN applications a
                    ON a.id = s.application_id
                LEFT JOIN selection_stages st
                    ON st.id = s.selection_stage_id
                   AND st.application_id = s.application_id
                WHERE a.user_id = ?
                ORDER BY s.start_at, s.id
                """,

                "予定ID",
                "応募ID",
                "選考ID",
                "予定名",
                "予定種別コード",
                "開始日時",
                "終了日時",
                "日付のみフラグ",
                "会議URL",
                "場所",
                "登録日時");
    }


    // 7. Export tasks
    private void exportTodos(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "todos.csv",

                """
                SELECT
                    t.id,
                    t.application_id,
                    st.id,
                    t.title,
                    t.description,
                    t.due_at,
                    t.is_due_date_only,
                    t.is_completed,
                    t.completed_at,
                    t.created_at
                FROM todos t
                JOIN applications a
                    ON a.id = t.application_id
                LEFT JOIN selection_stages st
                    ON st.id = t.selection_stage_id
                   AND st.application_id = t.application_id
                WHERE a.user_id = ?
                ORDER BY t.application_id, t.id
                """,

                "タスクID",
                "応募ID",
                "選考ID",
                "タスク名",
                "説明",
                "期限",
                "日付のみフラグ",
                "完了フラグ",
                "完了日時",
                "登録日時");
    }


    // 8. Export private selection experiences
    private void exportExperiences(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "experiences.csv",

                """
                SELECT
                    e.id,
                    e.application_id,
                    st.id,
                    e.title,
                    e.experience_type,
                    e.experienced_at,
                    e.format,
                    e.duration_minutes,
                    e.content,
                    e.reflection,
                    e.created_at,
                    e.updated_at
                FROM experiences e
                JOIN applications a
                    ON a.id = e.application_id
                LEFT JOIN selection_stages st
                    ON st.id = e.selection_stage_id
                   AND st.application_id = e.application_id
                WHERE a.user_id = ?
                ORDER BY e.application_id, e.id
                """,

                "体験ID",
                "応募ID",
                "選考ID",
                "タイトル",
                "体験種別コード",
                "実施日",
                "実施形式コード",
                "所要時間（分）",
                "内容",
                "振り返り",
                "登録日時",
                "更新日時");
    }


    // 9. Export private interview questions and answers
    private void exportQuestions(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "experience_questions.csv",

                """
                SELECT
                    q.id,
                    q.experience_id,
                    q.sort_order,
                    q.question,
                    q.answer
                FROM experience_questions q
                JOIN experiences e
                    ON e.id = q.experience_id
                JOIN applications a
                    ON a.id = e.application_id
                WHERE a.user_id = ?
                ORDER BY q.experience_id,
                         q.sort_order,
                         q.id
                """,

                "質問ID",
                "体験ID",
                "表示順",
                "質問",
                "回答");
    }


    // 10. Export private notes
    private void exportNotes(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "notes.csv",

                """
                SELECT
                    n.id,
                    n.application_id,
                    n.title,
                    n.content,
                    n.created_at,
                    n.updated_at
                FROM notes n
                JOIN applications a
                    ON a.id = n.application_id
                WHERE a.user_id = ?
                ORDER BY n.application_id, n.id
                """,

                "ノートID",
                "応募ID",
                "タイトル",
                "内容",
                "登録日時",
                "更新日時");
    }


    // 11. Export attachment metadata without storage object keys
    private void exportAttachmentMetadata(
            ZipOutputStream zip,
            CsvWriter.Budget budget,
            Long userId)
            throws IOException {

        writeCsvEntry(
                zip, budget, userId,

                "attachments.csv",

                """
                SELECT
                    f.id,
                    f.application_id,
                    n.id,
                    f.original_filename,
                    f.content_type,
                    f.size_bytes,
                    f.uploaded_at
                FROM attachments f
                JOIN applications a
                    ON a.id = f.application_id
                LEFT JOIN notes n
                    ON n.id = f.note_id
                   AND n.application_id = f.application_id
                WHERE a.user_id = ?
                ORDER BY f.application_id, f.id
                """,

                "ファイルID",
                "応募ID",
                "ノートID",
                "ファイル名",
                "ファイル形式",
                "サイズ（バイト）",
                "アップロード日時");
    }
}
