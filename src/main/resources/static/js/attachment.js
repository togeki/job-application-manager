(() => {

    const form =
        document.getElementById("attachmentUploadForm");

    if (!form) {
        return;
    }

    const MAX_FILE_BYTES =
        10 * 1024 * 1024;

    const allowedExtensions = new Set([
        "pdf", "png", "jpg", "jpeg", "webp",
        "docx", "xlsx", "pptx", "txt", "csv"
    ]);

    const input =
        document.getElementById("attachmentFile");

    const dropZone =
        document.getElementById("attachmentDropZone");

    const selectedLabel =
        document.getElementById("attachmentSelectedFile");

    const uploadButton =
        document.getElementById("attachmentUploadButton");

    const message =
        document.getElementById("attachmentUploadMessage");

    let selectedFile = null;

    let uploading = false;


    // Display a safe text-only message
    function showMessage(text = "", error = false) {

        message.textContent = text;

        message.hidden = !text;

        message.classList.toggle(
            "attachment-upload-error",
            error);
    }


    // Format file size for the selection preview
    function formatSize(bytes) {

        if (bytes >= 1024 * 1024) {

            return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
        }

        return `${(bytes / 1024).toFixed(1)} KB`;
    }


    // Validate file selection before sending a request
    function selectFiles(files) {

        selectedFile = null;

        selectedLabel.hidden = true;

        selectedLabel.textContent = "";

        uploadButton.disabled = true;

        showMessage();

        if (!files || files.length === 0) {
            return;
        }

        if (files.length !== 1) {

            input.value = "";

            showMessage(
                "一度に1ファイルずつ選択してください。",
                true);

            return;
        }

        const file = files[0];

        const extension =
            file.name.split(".").pop().toLowerCase();

        if (!allowedExtensions.has(extension)) {

            input.value = "";

            showMessage(
                "このファイル形式はアップロードできません。",
                true);

            return;
        }

        if (file.size === 0) {

            input.value = "";

            showMessage(
                "空のファイルはアップロードできません。",
                true);

            return;
        }

        if (file.size > MAX_FILE_BYTES) {

            input.value = "";

            showMessage(
                "ファイルサイズは10MB以内にしてください。",
                true);

            return;
        }

        selectedFile = file;

        selectedLabel.textContent =
            `${file.name}（${formatSize(file.size)}）`;

        selectedLabel.hidden = false;

        uploadButton.disabled = false;
    }


    // Handle normal file selection
    input.addEventListener("change", () => {

        if (!uploading) {

            selectFiles(input.files);
        }
    });


    // Enable drag and drop
    dropZone.addEventListener("dragover", event => {

        event.preventDefault();

        if (!uploading) {

            dropZone.classList.add("is-dragging");
        }
    });

    dropZone.addEventListener("dragleave", () => {

        dropZone.classList.remove("is-dragging");
    });

    dropZone.addEventListener("drop", event => {

        event.preventDefault();

        dropZone.classList.remove("is-dragging");

        if (uploading) {
            return;
        }

        input.value = "";

        selectFiles(event.dataTransfer?.files);
    });


    // Submit a CSRF-protected multipart request
    form.addEventListener("submit", async event => {

        event.preventDefault();

        if (uploading || !selectedFile) {
            return;
        }

        uploading = true;

        uploadButton.disabled = true;

        input.disabled = true;

        uploadButton.textContent =
            "アップロード中...";

        showMessage(
            "ファイルをアップロードしています。");

        const data = new FormData();

        data.append(
            "file",
            selectedFile,
            selectedFile.name);

        try {

            const response = await fetch(
                form.action,
                {
                    method: "POST",

                    credentials: "same-origin",

                    headers: {
                        [form.dataset.csrfHeader]:
                            form.dataset.csrfToken
                    },

                    body: data
                });

            if (response.status === 201) {

                // Reload the canonical detail URL and files tab
                window.history.replaceState(
                    window.history.state,
                    "",
                    form.dataset.returnUrl + "#files");

                window.location.reload();

                return;
            }

            if (response.redirected
                    || response.status === 401
                    || response.status === 403) {

                showMessage(
                    "認証情報を確認してください。ページを再読み込みしてから再試行してください。",
                    true);

            } else if (response.status === 413) {

                showMessage(
                    "ファイルサイズは10MB以内にしてください。",
                    true);

            } else if (
                response.status === 400
                && response.headers
                    .get("Content-Type")
                    ?.startsWith("text/plain")) {

                showMessage(
                    await response.text(),
                    true);

            } else if (response.status === 404) {

                showMessage(
                    "応募情報が見つかりません。",
                    true);

            } else {

                showMessage(
                    "アップロード結果を確認できませんでした。ファイル一覧を確認してください。",
                    true);
            }

        } catch (error) {

            showMessage(
                "通信結果を確認できませんでした。再送信する前にファイル一覧を確認してください。",
                true);

        } finally {

            uploading = false;

            input.disabled = false;

            uploadButton.disabled = !selectedFile;

            uploadButton.textContent =
                "アップロード";
        }
    });


    // Search the current application's file list
    const searchInput =
        document.getElementById("attachmentSearch");

    const rows = [
        ...document.querySelectorAll(
            "[data-attachment-row]")
    ];

    const searchEmpty =
        document.getElementById("attachmentSearchEmpty");

    const count =
        document.getElementById("attachmentCount");

    function normalizeSearch(value) {

        return value.normalize("NFKC")
            .toLowerCase();
    }

    searchInput?.addEventListener("input", () => {

        const keyword = normalizeSearch(
            searchInput.value
        ).trim();

        let visibleCount = 0;

        rows.forEach(row => {

            const filename = normalizeSearch(
                row.querySelector(
                    "[data-attachment-name]")
                    ?.textContent || ""
            );

            const visible =
                !keyword || filename.includes(keyword);

            row.hidden = !visible;

            if (visible) {

                visibleCount++;
            }
        });

        count.textContent = keyword
            ? `（${visibleCount}/${rows.length}）`
            : `（${rows.length}）`;

        searchEmpty.hidden =
            !keyword || visibleCount > 0;
    });

})();
