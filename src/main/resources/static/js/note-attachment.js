(() => {

    const dialog =
        document.getElementById("noteAttachmentDialog");

    const uploadForm =
        document.getElementById("noteAttachmentUploadForm");

    if (!dialog || !uploadForm) {
        return;
    }

    const MAX_FILE_BYTES = 10 * 1024 * 1024;

    const allowedExtensions = new Set([
        "pdf", "png", "jpg", "jpeg", "webp",
        "docx", "xlsx", "pptx", "txt", "csv"
    ]);

    const imageExtensions = new Map([
        ["image/png", "png"],
        ["image/jpeg", "jpg"],
        ["image/webp", "webp"]
    ]);

    const noteLabel =
        document.getElementById("attachmentTargetNote");

    const linkForm =
        document.getElementById("noteAttachmentLinkForm");

    const linkTarget =
        document.getElementById("linkTargetNoteId");

    const existingFile =
        document.getElementById("existingAttachment");

    const linkButton =
        document.getElementById("linkAttachmentButton");

    const fileInput =
        document.getElementById("noteAttachmentFile");

    const pasteZone =
        document.getElementById("noteAttachmentPasteZone");

    const selectedLabel =
        document.getElementById("noteAttachmentSelectedFile");

    const uploadButton =
        document.getElementById("noteAttachmentUploadButton");

    const message =
        document.getElementById("noteAttachmentMessage");

    let noteId = null;
    let selectedFile = null;
    let uploading = false;
    let linking = false;


    function showMessage(text = "", error = false) {

        message.textContent = text;
        message.hidden = !text;

        message.classList.toggle(
            "attachment-upload-error",
            error);
    }


    function updateButtons() {

        uploadButton.disabled =
            uploading || linking || !selectedFile;

        if (linkButton) {

            linkButton.disabled =
                uploading || linking || !existingFile.value;
        }
    }


    // Validate a file selected locally or pasted from the clipboard
    function selectFile(file) {

        selectedFile = null;

        selectedLabel.textContent = "";
        selectedLabel.hidden = true;

        showMessage();

        if (!file) {

            updateButtons();
            return;
        }

        const extension =
            file.name.split(".").pop().toLowerCase();

        if (!allowedExtensions.has(extension)) {

            fileInput.value = "";

            showMessage(
                "このファイル形式はアップロードできません。",
                true);

        } else if (file.size === 0) {

            fileInput.value = "";

            showMessage(
                "空のファイルはアップロードできません。",
                true);

        } else if (file.size > MAX_FILE_BYTES) {

            fileInput.value = "";

            showMessage(
                "ファイルサイズは10MB以内にしてください。",
                true);

        } else {

            selectedFile = file;

            const size = file.size >= 1048576
                ? `${(file.size / 1048576).toFixed(2)} MB`
                : `${(file.size / 1024).toFixed(1)} KB`;

            selectedLabel.textContent =
                `${file.name}（${size}）`;

            selectedLabel.hidden = false;
        }

        updateButtons();
    }


    // Open the attachment dialog for the selected saved note
    document.querySelectorAll(
        "[data-open-note-attachment]"
    ).forEach(button => {

        button.addEventListener("click", () => {

            noteId =
                button.dataset.targetNoteId;

            noteLabel.textContent =
                button.dataset.targetNoteTitle || "";

            if (linkTarget) {

                linkTarget.value = noteId;
            }

            if (existingFile) {

                existingFile.value = "";
            }

            fileInput.value = "";

            selectFile(null);

            dialog.showModal();
        });
    });


    // Add an already uploaded file to this note
    existingFile?.addEventListener(
        "change",
        updateButtons);

    linkForm?.addEventListener("submit", event => {

        if (!noteId
                || !existingFile.value
                || uploading
                || linking) {

            event.preventDefault();
            return;
        }

        linking = true;

        linkForm.action = existingFile.value;

        updateButtons();
    });


    // Choose a file normally
    fileInput.addEventListener("change", () => {

        if (!uploading && !linking) {

            selectFile(fileInput.files[0]);
        }
    });


    // Support pasting a screenshot inside the attachment dialog
    dialog.addEventListener("paste", event => {

        const items = [
            ...(event.clipboardData?.items || [])
        ];

        const imageItem = items.find(item =>
            item.kind === "file"
            && imageExtensions.has(item.type));

        if (!imageItem) {
            return;
        }

        event.preventDefault();

        if (uploading || linking) {
            return;
        }

        const pastedFile = imageItem.getAsFile();

        if (!pastedFile) {
            return;
        }

        const extension =
            imageExtensions.get(imageItem.type);

        const screenshot = new File(
            [pastedFile],
            `screenshot-${Date.now()}.${extension}`,
            {
                type: imageItem.type
            });

        fileInput.value = "";

        // Pasting selects the file but does not upload it automatically
        selectFile(screenshot);
    });


    // Optional drag and drop inside the paste area
    pasteZone.addEventListener("dragover", event => {

        event.preventDefault();
    });

    pasteZone.addEventListener("drop", event => {

        event.preventDefault();

        if (uploading || linking) {
            return;
        }

        const files = event.dataTransfer?.files;

        fileInput.value = "";

        if (!files || files.length !== 1) {

            selectFile(null);

            showMessage(
                "一度に1ファイルずつ選択してください。",
                true);

            return;
        }

        selectFile(files[0]);
    });


    // Upload and associate the new file in one request
    uploadForm.addEventListener("submit", async event => {

        event.preventDefault();

        if (uploading
                || linking
                || !noteId
                || !selectedFile) {

            return;
        }

        uploading = true;

        let succeeded = false;

        updateButtons();

        fileInput.disabled = true;

        uploadButton.textContent =
            "アップロード中...";

        showMessage(
            "ファイルをアップロードしています。");

        const data = new FormData();

        data.append("noteId", noteId);

        data.append(
            "file",
            selectedFile,
            selectedFile.name);

        try {

            const response = await fetch(
                uploadForm.action,
                {
                    method: "POST",

                    credentials: "same-origin",

                    headers: {
                        [uploadForm.dataset.csrfHeader]:
                            uploadForm.dataset.csrfToken
                    },

                    body: data
                });

            if (response.status === 201) {

                succeeded = true;

                window.history.replaceState(
                    window.history.state,
                    "",
                    uploadForm.dataset.returnUrl + "#notes");

                window.location.reload();

                return;
            }

            if (response.redirected
                    || response.status === 401
                    || response.status === 403) {

                showMessage(
                    "認証情報を確認してください。ページを再読み込みしてください。",
                    true);

            } else if (response.status === 404) {

                showMessage(
                    "応募情報またはノートが見つかりません。",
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

            if (!succeeded) {

                uploading = false;

                fileInput.disabled = false;

                uploadButton.textContent =
                    "アップロード";

                updateButtons();
            }
        }
    });


    // Prevent the dialog from closing during a write operation
    dialog.querySelectorAll(
        "[data-close-note-attachment]"
    ).forEach(button => {

        button.addEventListener("click", () => {

            if (!uploading && !linking) {

                dialog.close();
            }
        });
    });

    dialog.addEventListener("cancel", event => {

        if (uploading || linking) {

            event.preventDefault();
        }
    });


    // Image preview
    const previewDialog =
        document.getElementById("attachmentPreviewDialog");

    const previewImage =
        document.getElementById("attachmentPreviewImage");

    const previewFilename =
        document.getElementById("attachmentPreviewFilename");

    const previewStatus =
        document.getElementById("attachmentPreviewStatus");

    document.querySelectorAll(
        "[data-preview-url]"
    ).forEach(button => {

        button.addEventListener("click", () => {

            previewImage.hidden = true;

            previewImage.removeAttribute("src");

            previewFilename.textContent =
                button.dataset.previewName || "";

            previewStatus.textContent =
                "画像を読み込んでいます...";

            previewStatus.hidden = false;

            previewDialog.showModal();

            // Request the protected preview only after user interaction
            previewImage.src =
                button.dataset.previewUrl;
        });
    });

    previewImage.addEventListener("load", () => {

        if (previewDialog.open) {

            previewImage.hidden = false;

            previewStatus.hidden = true;
        }
    });

    previewImage.addEventListener("error", () => {

        if (previewDialog.open) {

            previewImage.hidden = true;

            previewStatus.textContent =
                "画像を表示できませんでした。元のファイルをダウンロードしてください。";

            previewStatus.hidden = false;
        }
    });

    previewDialog.querySelectorAll(
        "[data-close-attachment-preview]"
    ).forEach(button => {

        button.addEventListener("click", () => {

            previewDialog.close();
        });
    });

    previewDialog.addEventListener("close", () => {

        previewImage.hidden = true;

        previewImage.removeAttribute("src");
    });

})();
