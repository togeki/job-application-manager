(() => {

    const dialog =
        document.getElementById("experienceDialog");

    const form =
        document.getElementById("experienceForm");

    if (!dialog || !form) {
        return;
    }

    const MAX_QUESTIONS = 50;
    const MAX_QUESTION_LENGTH = 2000;

    const dialogTitle =
        document.getElementById("experienceDialogTitle");

    const stageInput =
        document.getElementById("experienceStage");

    const titleInput =
        document.getElementById("experienceTitle");

    const dateInput =
        document.getElementById("experienceDate");

    const typeInput =
        document.getElementById("experienceType");

    const formatInput =
        document.getElementById("experienceFormat");

    const durationInput =
        document.getElementById("experienceDuration");

    const contentInput =
        document.getElementById("experienceContent");

    const reflectionInput =
        document.getElementById("experienceReflection");

    const advanced =
        document.getElementById("experienceAdvanced");

    const rows =
        document.getElementById("experienceQuestionRows");

    const template =
        document.getElementById("experienceQuestionTemplate");

    const bulkArea =
        document.getElementById("bulkQuestionArea");

    const bulkInput =
        document.getElementById("bulkQuestions");

    const questionHint =
        document.getElementById("experienceQuestionHint");

    const addQuestionButton =
        document.getElementById("addExperienceQuestion");

    const today = dialog.dataset.today || "";

    let previousStageTitle = "";
    let previousSuggestedDate = "";


    // Experience sub-tabs

    const tabs = [
        ...document.querySelectorAll(
            "[data-experience-tab]")
    ];

    const panels = [
        ...document.querySelectorAll(
            "[data-experience-panel]")
    ];

    function activateSubTab(name) {

        const communityPanel =
            document.getElementById(
                "experience-community");

        // Load community content on the first visit
        if (name === "community"
                && communityPanel
                && communityPanel.dataset.communityLoaded
                    !== "true") {

            window.location.assign(
                communityPanel.dataset.communityUrl);

            return;
        }

        tabs.forEach(tab => {

            const active =
                tab.dataset.experienceTab === name;

            tab.setAttribute(
                "aria-selected",
                String(active));

            tab.tabIndex = active ? 0 : -1;
        });

        panels.forEach(panel => {

            panel.hidden =
                panel.dataset.experiencePanel !== name;
        });
    }

    tabs.forEach((tab, index) => {

        tab.addEventListener("click", () => {

            activateSubTab(
                tab.dataset.experienceTab);
        });

        tab.addEventListener("keydown", event => {

            let nextIndex = index;

            switch (event.key) {

                case "ArrowRight":
                    nextIndex =
                        (index + 1) % tabs.length;
                    break;

                case "ArrowLeft":
                    nextIndex =
                        (index - 1 + tabs.length)
                        % tabs.length;
                    break;

                case "Home":
                    nextIndex = 0;
                    break;

                case "End":
                    nextIndex = tabs.length - 1;
                    break;

                default:
                    return;
            }

            event.preventDefault();

            activateSubTab(
                tabs[nextIndex].dataset.experienceTab);

            tabs[nextIndex].focus();
        });
    });

    // Restore the community tab after loading or filtering
    const communityPanel =
        document.getElementById(
            "experience-community");

    if (communityPanel?.dataset.communityLoaded === "true") {

        document.getElementById(
            "detail-tab-experience")?.click();

        activateSubTab("community");
    }

    function showPrivateExperienceTab() {

        document.getElementById(
            "detail-tab-experience")?.click();

        activateSubTab("private");
    }

    // Question row management

    function getQuestionRows() {

        return [
            ...rows.querySelectorAll(
                ".experience-question-row")
        ];
    }

    function showQuestionHint(message = "") {

        questionHint.textContent = message;

        questionHint.hidden = !message;
    }

    function reindexQuestions() {

        const questionRows = getQuestionRows();

        questionRows.forEach((row, index) => {

            row.querySelector(
                ".question-number").textContent =
                    `Q${index + 1}`;

            const question =
                row.querySelector(
                    "[data-question-input]");

            const answer =
                row.querySelector(
                    "[data-answer-input]");

            question.name =
                `questions[${index}].question`;

            answer.name =
                `questions[${index}].answer`;

            question.id =
                `experienceQuestion${index}`;

            answer.id =
                `experienceAnswer${index}`;

            question.setAttribute(
                "aria-label",
                `質問 ${index + 1}`);

            answer.setAttribute(
                "aria-label",
                `質問 ${index + 1} の回答`);
        });

        addQuestionButton.disabled =
            questionRows.length >= MAX_QUESTIONS;
    }

    function addQuestion(
            question = "",
            answer = "",
            focus = false) {

        if (getQuestionRows().length
                >= MAX_QUESTIONS) {

            showQuestionHint(
                "質問は50件まで登録できます。");

            return false;
        }

        const row =
            template.content.firstElementChild
                .cloneNode(true);

        const questionInput =
            row.querySelector(
                "[data-question-input]");

        const answerInput =
            row.querySelector(
                "[data-answer-input]");

        questionInput.value = question;
        answerInput.value = answer;

        if (answer.trim()) {

            row.querySelector(
                "[data-answer-area]").hidden = false;

            row.querySelector(
                "[data-toggle-answer]").hidden = true;
        }

        rows.append(row);

        reindexQuestions();

        if (focus) {
            questionInput.focus();
        }

        return true;
    }

    addQuestionButton.addEventListener(
        "click",
        () => {

            showQuestionHint();

            addQuestion("", "", true);
        });

    // Handle dynamic question controls
    rows.addEventListener("click", event => {

        const removeButton =
            event.target.closest(
                "[data-remove-question]");

        const answerButton =
            event.target.closest(
                "[data-toggle-answer]");

        if (removeButton) {

            const row =
                removeButton.closest(
                    ".experience-question-row");

            row.remove();

            reindexQuestions();

            showQuestionHint();

        } else if (answerButton) {

            const row =
                answerButton.closest(
                    ".experience-question-row");

            row.querySelector(
                "[data-answer-area]").hidden = false;

            answerButton.hidden = true;

            row.querySelector(
                "[data-answer-input]").focus();
        }
    });


    // Bulk question entry

    document.getElementById(
        "toggleBulkQuestions")
        .addEventListener("click", () => {

            bulkArea.hidden = !bulkArea.hidden;

            if (!bulkArea.hidden) {
                bulkInput.focus();
            }
        });

    document.getElementById(
        "applyBulkQuestions")
        .addEventListener("click", () => {

            const questions =
                bulkInput.value
                    .split(/\r?\n/)
                    .map(line => line.trim())
                    .filter(Boolean);

            if (!questions.length) {

                showQuestionHint(
                    "質問を入力してください。");

                return;
            }

            if (questions.some(question =>
                    question.length >
                    MAX_QUESTION_LENGTH)) {

                showQuestionHint(
                    "各質問は2000文字以内で入力してください。");

                return;
            }

            // Ignore fully empty question rows
            const emptyRows =
                getQuestionRows().filter(row => {

                    const question =
                        row.querySelector(
                            "[data-question-input]")
                            .value.trim();

                    const answer =
                        row.querySelector(
                            "[data-answer-input]")
                            .value.trim();

                    return !question && !answer;
                });

            const existingCount =
                getQuestionRows().length
                    - emptyRows.length;

            if (existingCount + questions.length
                    > MAX_QUESTIONS) {

                showQuestionHint(
                    "質問は合計50件まで登録できます。");

                return;
            }

            emptyRows.forEach(row => row.remove());

            questions.forEach(question => {

                addQuestion(question);
            });

            bulkInput.value = "";
            bulkArea.hidden = true;

            showQuestionHint();

            reindexQuestions();
        });


    // Stage-based suggestions

    function suggestExperienceType(
            stageName,
            scheduleType) {

        if (stageName.includes(
                "グループディスカッション")) {

            return "GROUP_DISCUSSION";
        }

        if (stageName.includes("面接")
                || stageName.includes("面談")) {

            return "INTERVIEW";
        }

        if (stageName.includes("書類")) {
            return "DOCUMENT";
        }

        if (stageName.includes("説明会")) {
            return "BRIEFING";
        }

        if (stageName.includes("検査")
                || stageName.includes("試験")
                || stageName.includes("テスト")) {

            return "EXAM";
        }

        if ([
            "INTERVIEW",
            "EXAM",
            "BRIEFING"
        ].includes(scheduleType)) {

            return scheduleType;
        }

        return "OTHER";
    }

    function applyStageSuggestions(force = false) {

        const selected =
            stageInput.selectedOptions[0];

        if (!selected || !selected.value) {

            previousStageTitle = "";

            return;
        }

        const stageName =
            selected.textContent.trim();

        const scheduleDate =
            selected.dataset.stageDate || "";

        const scheduleType =
            selected.dataset.stageType || "";

        const suggestedDate =
            scheduleDate && scheduleDate <= today
                ? scheduleDate
                : today;

        // Preserve titles that were manually edited
        if (force
                || !titleInput.value.trim()
                || titleInput.value.trim()
                    === previousStageTitle) {

            titleInput.value = stageName;
        }

        // Preserve dates that were manually edited
        if (force
                || dateInput.value ===
                    previousSuggestedDate) {

            dateInput.value = suggestedDate;
        }

        typeInput.value =
            suggestExperienceType(
                stageName,
                scheduleType);

        previousStageTitle = stageName;
        previousSuggestedDate = suggestedDate;
    }

    stageInput.addEventListener("change", () => {

        applyStageSuggestions();
    });


    // Reset the dialog for a new operation

    function clearDialog() {

        stageInput.value = "";
        titleInput.value = "";
        dateInput.value = today;
        typeInput.value = "OTHER";

        formatInput.value = "";
        durationInput.value = "";
        contentInput.value = "";
        reflectionInput.value = "";

        previousStageTitle = "";
        previousSuggestedDate = today;

        rows.replaceChildren();

        bulkInput.value = "";
        bulkArea.hidden = true;

        advanced.open = false;

        dialog.querySelector(
            ".experience-errors")?.remove();

        showQuestionHint();
    }

    function openCreateDialog(stageId = "") {

        showPrivateExperienceTab();

        clearDialog();

        dialogTitle.textContent =
            "選考体験を記録";

        form.action =
            form.dataset.createAction;

        if (stageId) {

            stageInput.value = stageId;

            applyStageSuggestions(true);
        }

        addQuestion();

        dialog.showModal();
    }

    document.getElementById(
        "openExperienceDialog")
        .addEventListener("click", () => {

            openCreateDialog();
        });


    // Quick entry from a selection stage card

    document.querySelectorAll(
        "[data-record-experience]")
        .forEach(button => {

            button.addEventListener("click", () => {

                const card =
                    button.closest(
                        "[data-stage-card]");

                const menu =
                    button.closest("details");

                if (menu) {
                    menu.open = false;
                }

                openCreateDialog(
                    card?.dataset.stageId || "");
            });
        });


    // Edit an existing experience

    document.querySelectorAll(
        "[data-edit-experience]")
        .forEach(button => {

            button.addEventListener("click", () => {

                const card =
                    button.closest(
                        ".experience-card");

                showPrivateExperienceTab();

                clearDialog();

                dialogTitle.textContent =
                    "選考体験を編集";

                form.action =
                    card.dataset.editAction;

                stageInput.value =
                    card.dataset.stageId || "";

                titleInput.value =
                    card.dataset.title || "";

                dateInput.value =
                    card.dataset.date || "";

                typeInput.value =
                    card.dataset.type || "OTHER";

                formatInput.value =
                    card.dataset.format || "";

                durationInput.value =
                    card.dataset.duration || "";

                contentInput.value =
                    card.querySelector(
                        "[data-experience-content]")
                        ?.textContent || "";

                reflectionInput.value =
                    card.querySelector(
                        "[data-experience-reflection]")
                        ?.textContent || "";

                previousStageTitle =
                    stageInput.value
                        ? stageInput.selectedOptions[0]
                            .textContent.trim()
                        : "";

                previousSuggestedDate = "";

                card.querySelectorAll(
                    "[data-experience-question]")
                    .forEach(item => {

                        const question =
                            item.querySelector(
                                "[data-question-text]")
                                ?.textContent || "";

                        const answer =
                            item.querySelector(
                                "[data-answer-text]")
                                ?.textContent || "";

                        addQuestion(question, answer);
                    });

                if (!getQuestionRows().length) {

                    addQuestion();
                }

                advanced.open = Boolean(
                    formatInput.value
                    || durationInput.value
                    || reflectionInput.value);

                dialog.showModal();
            });
        });


    // Close without saving

    dialog.querySelectorAll(
        "[data-close-experience]")
        .forEach(button => {

            button.addEventListener("click", () => {

                dialog.close();
            });
        });


    // Final client-side validation

    form.addEventListener("submit", event => {

        reindexQuestions();

        if (bulkInput.value.trim()) {

            event.preventDefault();

            bulkArea.hidden = false;

            showQuestionHint(
                "一括入力した質問を追加してください。");

            bulkInput.focus();

            return;
        }

        if (!stageInput.value
                && !titleInput.value.trim()) {

            event.preventDefault();

            titleInput.setCustomValidity(
                "タイトルを入力してください。");

            titleInput.reportValidity();

            return;
        }

        for (const row of getQuestionRows()) {

            const question =
                row.querySelector(
                    "[data-question-input]");

            const answer =
                row.querySelector(
                    "[data-answer-input]");

            if (!question.value.trim()
                    && answer.value.trim()) {

                event.preventDefault();

                showQuestionHint(
                    "回答に対応する質問を入力してください。");

                question.focus();

                return;
            }
        }
    });

    titleInput.addEventListener("input", () => {

        titleInput.setCustomValidity("");
    });

    stageInput.addEventListener("change", () => {

        titleInput.setCustomValidity("");
    });

    dialog.addEventListener("close", () => {

        titleInput.setCustomValidity("");
    });


    // Restore the form after server-side validation errors

    if (dialog.dataset.open === "true") {

        showPrivateExperienceTab();

        reindexQuestions();

        if (!getQuestionRows().length) {

            addQuestion();
        }

        advanced.open = true;

        dialog.showModal();

    } else {

        reindexQuestions();
    }

})();
