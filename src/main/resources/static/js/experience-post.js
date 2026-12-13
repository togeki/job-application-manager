(() => {

    const MAX_QUESTIONS = 50;

    const editor = document.getElementById(
        "experienceShareEditor");

    const preview = document.getElementById(
        "experienceSharePreview");

    // Nothing to initialize during normal page rendering
    if (!editor && !preview) {
        return;
    }

    function activateExperienceTab() {

        document.getElementById(
            "detail-tab-experience")?.click();

        document.getElementById(
            "experience-tab-private")?.click();
    }

    activateExperienceTab();


    // Sharing editor

    if (editor) {

        const form =
            document.getElementById(
                "experienceShareForm");

        const rows =
            document.getElementById(
                "shareQuestionRows");

        const template =
            document.getElementById(
                "shareQuestionTemplate");

        const addButton =
            document.getElementById(
                "addShareQuestion");

        const counter =
            document.getElementById(
                "shareQuestionCount");

        const hint =
            document.getElementById(
                "shareQuestionHint");

        function getRows() {

            return [
                ...rows.querySelectorAll(
                    ".share-question-row")
            ];
        }

        function showHint(message = "") {

            hint.textContent = message;
            hint.hidden = !message;
        }

        // Update submitted indexes and selected question count
        function reindexQuestions() {

            const questionRows = getRows();

            let selectedCount = 0;

            questionRows.forEach((row, index) => {

                const selected =
                    row.querySelector(
                        "[data-share-selected]");

                const question =
                    row.querySelector(
                        "[data-share-question]");

                row.querySelector(
                    "[data-share-question-number]")
                    .textContent =
                        `質問 ${index + 1}`;

                selected.name =
                    `questions[${index}].selected`;

                question.name =
                    `questions[${index}].question`;

                question.id =
                    `shareQuestion${index}`;

                question.setAttribute(
                    "aria-label",
                    `共有する質問 ${index + 1}`);

                if (selected.checked) {
                    selectedCount++;
                }

                row.classList.toggle(
                    "share-question-selected",
                    selected.checked);
            });

            counter.textContent =
                `${selectedCount}件選択中`;

            addButton.disabled =
                questionRows.length >= MAX_QUESTIONS;
        }


        // Append an independently editable question
        addButton.addEventListener("click", () => {

            if (getRows().length >= MAX_QUESTIONS) {

                showHint(
                    "質問は50件まで共有できます。");

                return;
            }

            const row =
                template.content.firstElementChild
                    .cloneNode(true);

            rows.append(row);

            reindexQuestions();

            row.querySelector(
                "[data-share-question]").focus();

            showHint();
        });


        // Remove questions from the sharing draft only
        rows.addEventListener("click", event => {

            const button =
                event.target.closest(
                    "[data-remove-share-question]");

            if (!button) {
                return;
            }

            button.closest(
                ".share-question-row").remove();

            reindexQuestions();

            showHint();
        });


        rows.addEventListener("change", event => {

            if (event.target.matches(
                    "[data-share-selected]")) {

                reindexQuestions();

                showHint();
            }
        });


        // Validate the sharing draft before sending it
        form.addEventListener("submit", event => {

            reindexQuestions();

            const selectedRows =
                getRows().filter(row =>
                    row.querySelector(
                        "[data-share-selected]").checked);

            for (const row of selectedRows) {

                const question =
                    row.querySelector(
                        "[data-share-question]");

                if (!question.value.trim()) {

                    event.preventDefault();

                    showHint(
                        "共有する質問を入力してください。");

                    question.focus();

                    return;
                }
            }

            const content =
                document.getElementById(
                    "shareContent").value.trim();

            const advice =
                document.getElementById(
                    "shareAdvice").value.trim();

            if (!selectedRows.length
                    && !content
                    && !advice) {

                event.preventDefault();

                showHint(
                    "質問、共有内容、アドバイスのいずれかを入力してください。");

                hint.scrollIntoView({
                    block: "nearest"
                });

                return;
            }

            showHint();
        });


        // Close without saving or publishing
        editor.querySelectorAll(
            "[data-close-share-editor]")
            .forEach(button => {

                button.addEventListener("click", () => {

                    editor.close();
                });
            });


        // Open optional fields if server validation failed
        if (editor.querySelector(".experience-errors")) {

            document.getElementById(
                "shareAdvanced").open = true;
        }

        reindexQuestions();

        editor.showModal();
    }


    // Sharing preview

    if (preview) {

        const confirmation =
            document.getElementById(
                "confirmExperienceShare");

        const publishButton =
            document.getElementById(
                "publishExperienceButton");

        const cancelForm =
            document.getElementById(
                "shareCancelForm");

        const publishForm =
            document.getElementById(
                "sharePublishForm");

        function updatePublishButton() {

            publishButton.disabled =
                !confirmation.checked;
        }

        // Explicit confirmation is required
        confirmation.checked = false;

        confirmation.addEventListener(
            "change",
            updatePublishButton);

        updatePublishButton();


        // Prevent accidental submission
        publishForm.addEventListener(
            "submit",
            event => {

                if (!confirmation.checked) {

                    event.preventDefault();

                    confirmation.reportValidity();
                }
            });


        // Escape cancels the server-side preview
        preview.addEventListener(
            "cancel",
            event => {

                event.preventDefault();

                cancelForm.requestSubmit();
            });

        preview.showModal();
    }

})();
