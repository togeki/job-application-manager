(() => {

    const dialog =
        document.getElementById("noteDialog");

    const form =
        document.getElementById("noteForm");

    if (!dialog || !form) {
        return;
    }

    const dialogTitle =
        document.getElementById("noteDialogTitle");

    const titleInput =
        document.getElementById("noteTitle");

    const contentInput =
        document.getElementById("noteContent");

    const characterCount =
        document.getElementById(
            "noteCharacterCount");

    const errors =
        document.getElementById("noteErrors");

    const cards = [
        ...document.querySelectorAll(
            "[data-note-card]")
    ];

    const searchInput =
        document.getElementById("noteSearch");

    const count =
        document.getElementById("noteCount");

    const searchEmpty =
        document.getElementById("noteSearchEmpty");


    // Update the current content length
    function updateCharacterCount() {

        characterCount.textContent =
            contentInput.value.length;
    }


    // Remove validation messages from a previous submission
    function clearErrors() {

        if (errors) {

            errors.hidden = true;
        }

        titleInput.setCustomValidity("");
        contentInput.setCustomValidity("");
    }


    // Open an empty note editor
    document.getElementById("openNoteDialog")
        ?.addEventListener("click", () => {

            clearErrors();

            form.action =
                form.dataset.createAction;

            dialogTitle.textContent =
                "ノートを作成";

            titleInput.value = "";
            contentInput.value = "";

            updateCharacterCount();

            dialog.showModal();

            titleInput.focus();
        });


    // Open the editor with the current private note
    document.querySelectorAll("[data-edit-note]")
        .forEach(button => {

            button.addEventListener("click", () => {

                const card =
                    button.closest("[data-note-card]");

                if (!card) {
                    return;
                }

                clearErrors();

                form.action =
                    card.dataset.editAction;

                dialogTitle.textContent =
                    "ノートを編集";

                titleInput.value =
                    card.querySelector(
                        "[data-note-title]")
                        ?.textContent || "";

                contentInput.value =
                    card.querySelector(
                        "[data-note-content]")
                        ?.textContent || "";

                updateCharacterCount();

                dialog.showModal();

                titleInput.focus();
            });
        });


    // Close the editor without saving
    dialog.querySelectorAll("[data-close-note]")
        .forEach(button => {

            button.addEventListener("click", () => {

                dialog.close();
            });
        });


    titleInput.addEventListener("input", () => {

        titleInput.setCustomValidity("");
    });

    contentInput.addEventListener(
        "input",
        updateCharacterCount);


    // Reject whitespace-only titles before submission
    form.addEventListener("submit", event => {

        if (!titleInput.value.trim()) {

            event.preventDefault();

            titleInput.setCustomValidity(
                "タイトルを入力してください。");

            titleInput.reportValidity();
        }
    });


    // Normalize text for local searching
    function normalizeSearch(value) {

        return value
            .normalize("NFKC")
            .toLowerCase();
    }


    // Filter note titles and full note content
    function filterNotes() {

        const keyword = normalizeSearch(
            searchInput?.value || ""
        ).trim();

        let visibleCount = 0;

        cards.forEach(card => {

            const title =
                card.querySelector("[data-note-title]")
                    ?.textContent || "";

            const content =
                card.querySelector("[data-note-content]")
                    ?.textContent || "";

            const searchable = normalizeSearch(
                title + "\n" + content
            );

            const visible =
                !keyword || searchable.includes(keyword);

            card.hidden = !visible;

            if (visible) {
                visibleCount++;
            }
        });

        if (count) {

            count.textContent = keyword
                ? `（${visibleCount}/${cards.length}）`
                : `（${cards.length}）`;
        }

        if (searchEmpty) {

            searchEmpty.hidden =
                !keyword || visibleCount > 0;
        }
    }

    searchInput?.addEventListener(
        "input",
        filterNotes);


    // Restore the editor after server-side validation errors
    updateCharacterCount();

    if (dialog.dataset.open === "true") {

        document.getElementById(
            "detail-tab-notes")?.click();

        dialog.showModal();
    }

})();
