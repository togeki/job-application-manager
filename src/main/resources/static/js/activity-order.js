
(() => {

    const workflow =
        document.getElementById("activityWorkflow");

    const sortMode =
        document.getElementById("activitySortMode");

    const orderForm =
        document.getElementById("stageOrderForm");

    const orderFields =
        document.getElementById("stageOrderFields");

    const planningDialog =
        document.getElementById("planningDialog");

    const openPlanningButton =
        document.getElementById("openPlanningDialog");

    if (!workflow || !sortMode || !orderForm ||
            !orderFields || !planningDialog ||
            !openPlanningButton) {

        return;
    }

    const planningForm =
        planningDialog.querySelector("form");

    // Read the original manual order from the server
    const stageCards = [
        ...workflow.querySelectorAll("[data-stage-card]")
    ];

    const independentCards = [
        ...workflow.querySelectorAll(".standalone-schedule")
    ];

    const manualCards = [
        ...stageCards,
        ...independentCards
    ];

    const originalStageIds = stageCards.map(
        card => card.dataset.stageId
    );

    const storageKey =
        "jobmanager.activitySort."
        + workflow.dataset.applicationId;

    let draggedId = null;
    let submitting = false;

    // ---------------------------------------
    // Persist the selected display mode
    // ---------------------------------------

    function restoreSortMode() {

        try {

            const savedMode =
                sessionStorage.getItem(storageKey);

            if (savedMode === "manual" ||
                    savedMode === "date") {

                sortMode.value = savedMode;
            }

        } catch (error) {

            console.warn(
                "Could not restore the activity sort mode.",
                error);
        }
    }

    function rememberSortMode() {

        try {

            sessionStorage.setItem(
                storageKey,
                sortMode.value);

        } catch (error) {

            console.warn(
                "Could not save the activity sort mode.",
                error);
        }
    }

    // ---------------------------------------
    // Save a new manual order
    // ---------------------------------------

    function saveOrder(stageIds) {

        if (submitting) {
            return;
        }

        // Skip unchanged orders
        if (stageIds.every(
                (id, index) =>
                    id === originalStageIds[index])) {

            return;
        }

        submitting = true;

        orderFields.replaceChildren();

        stageIds.forEach(stageId => {

            const input =
                document.createElement("input");

            input.type = "hidden";
            input.name = "stageIds";
            input.value = stageId;

            orderFields.appendChild(input);
        });

        orderForm.requestSubmit();
    }

    // ---------------------------------------
    // Move a stage using an arrow button
    // ---------------------------------------

    function moveStage(stageId, direction) {

        const orderedIds = [...originalStageIds];

        const currentIndex =
            orderedIds.indexOf(stageId);

        const targetIndex =
            currentIndex + direction;

        if (currentIndex < 0 ||
                targetIndex < 0 ||
                targetIndex >= orderedIds.length) {

            return;
        }

        [
            orderedIds[currentIndex],
            orderedIds[targetIndex]
        ] = [
            orderedIds[targetIndex],
            orderedIds[currentIndex]
        ];

        saveOrder(orderedIds);
    }

    // ---------------------------------------
    // Drag and drop
    // ---------------------------------------

    function clearDropTargets() {

        stageCards.forEach(card => {

            card.classList.remove(
                "drop-before",
                "drop-after");
        });
    }

    function finishDrag() {

        clearDropTargets();

        stageCards.forEach(card => {

            card.classList.remove("is-dragging");
        });

        draggedId = null;
    }

    // Find whether the pointer is above the card center
    function isDropBefore(event, card) {

        const rect =
            card.getBoundingClientRect();

        return event.clientY <
                rect.top + rect.height / 2;
    }

    workflow.addEventListener("dragover", event => {

        if (!draggedId ||
                sortMode.value !== "manual") {

            return;
        }

        const target =
            event.target.closest("[data-stage-card]");

        clearDropTargets();

        if (!target ||
                target.dataset.stageId === draggedId) {

            return;
        }

        event.preventDefault();

        event.dataTransfer.dropEffect = "move";

        target.classList.add(
            isDropBefore(event, target)
                ? "drop-before"
                : "drop-after");
    });

    workflow.addEventListener("drop", event => {

        if (!draggedId ||
                sortMode.value !== "manual") {

            return;
        }

        const target =
            event.target.closest("[data-stage-card]");

        if (!target ||
                target.dataset.stageId === draggedId) {

            finishDrag();
            return;
        }

        event.preventDefault();

        const targetId = target.dataset.stageId;

        const orderedIds = originalStageIds.filter(
            id => id !== draggedId
        );

        let targetIndex =
            orderedIds.indexOf(targetId);

        if (targetIndex < 0) {

            finishDrag();
            return;
        }

        if (!isDropBefore(event, target)) {

            targetIndex++;
        }

        orderedIds.splice(
            targetIndex,
            0,
            draggedId);

        finishDrag();

        saveOrder(orderedIds);
    });

    // ---------------------------------------
    // Create manual ordering controls
    // ---------------------------------------

    function createMoveButton(
            text, label, disabled, onClick) {

        const button =
            document.createElement("button");

        button.type = "button";

        button.className =
            "icon-button stage-move-button";

        button.textContent = text;

        button.title = label;

        button.setAttribute("aria-label", label);

        button.disabled = disabled;

        button.addEventListener("click", onClick);

        return button;
    }

    function addOrderControls(card, index) {

        const heading =
            card.querySelector(".activity-heading");

        const stageId =
            card.dataset.stageId;

        const controls =
            document.createElement("div");

        controls.className =
            "activity-order-controls";

        // Drag handle
        const handle =
            document.createElement("span");

        handle.className = "drag-handle";

        handle.draggable = true;

        handle.textContent = "⠿";

        handle.title = "ドラッグして並べ替え";

        handle.setAttribute("aria-hidden", "true");

        handle.addEventListener("dragstart", event => {

            if (sortMode.value !== "manual") {

                event.preventDefault();
                return;
            }

            draggedId = stageId;

            event.dataTransfer.effectAllowed = "move";

            event.dataTransfer.setData(
                "text/plain", stageId);

            card.classList.add("is-dragging");
        });

        handle.addEventListener(
            "dragend", finishDrag);

        // Keyboard and mobile alternatives
        const upButton = createMoveButton(
            "↑",
            "上に移動",
            index === 0,
            () => moveStage(stageId, -1)
        );

        const downButton = createMoveButton(
            "↓",
            "下に移動",
            index === stageCards.length - 1,
            () => moveStage(stageId, 1)
        );

        controls.append(
            handle,
            upButton,
            downButton);

        heading.prepend(controls);
    }

    stageCards.forEach(addOrderControls);

    // ---------------------------------------
    // Insert a selection stage
    // ---------------------------------------

    function createInsertRow(beforeStageId) {

        const row =
            document.createElement("div");

        row.className = "stage-insert-row";

        const button =
            document.createElement("button");

        button.type = "button";

        button.className = "stage-insert-button";

        button.textContent = "＋";

        button.title = "ここにステップを追加";

        button.setAttribute(
            "aria-label",
            "ここにステップを追加");

        button.addEventListener("click", () => {

            // Reuse the existing create dialog
            openPlanningButton.click();

            // Set the insertion position after clearing the form
            planningForm.elements
                .namedItem("beforeStageId")
                .value = beforeStageId;
        });

        row.appendChild(button);

        return row;
    }

    function removeInsertRows() {

        workflow
            .querySelectorAll(".stage-insert-row")
            .forEach(row => row.remove());
    }

    // ---------------------------------------
    // Date sorting
    // ---------------------------------------

    function getScheduleKey(data) {

        if (!data.eventDate) {

            return "9999-12-31T99:99";
        }

        // Unknown times appear after timed events
        // on the same date
        const time =
            data.startTime || "99:99";

        return data.eventDate + "T" + time;
    }

    function getCardDateKey(card) {

        if (card.hasAttribute("data-stage-card")) {

            const schedules = [
                ...card.querySelectorAll(
                    "[data-planning-schedule]")
            ];

            if (schedules.length === 0) {

                return "9999-12-31T99:99";
            }

            // Use the earliest linked schedule
            return schedules
                .map(schedule =>
                    getScheduleKey(schedule.dataset))
                .sort()[0];
        }

        // Read independent schedule information
        const editButton =
            card.querySelector(
                "[data-edit-detail-schedule]");

        return editButton
            ? getScheduleKey(editButton.dataset)
            : "9999-12-31T99:99";
    }

    // ---------------------------------------
    // Render the selected order
    // ---------------------------------------

    function renderOrder() {

        removeInsertRows();

        const manual =
            sortMode.value === "manual";

        const cards = manual
            ? manualCards
            : [...manualCards].sort((a, b) =>

                getCardDateKey(a).localeCompare(
                    getCardDateKey(b))
            );

        // Move existing DOM elements, preserving event listeners
        cards.forEach(card => {

            workflow.appendChild(card);
        });

        workflow
            .querySelectorAll(".activity-order-controls")
            .forEach(controls => {

                controls.hidden = !manual;
            });

        // Show insertion points only in manual mode
        if (manual) {

            stageCards.forEach(card => {

                workflow.insertBefore(
                    createInsertRow(card.dataset.stageId),
                    card);
            });
        }
    }

    sortMode.addEventListener("change", () => {

        finishDrag();

        rememberSortMode();

        renderOrder();
    });

    // Initialize the activity workspace
    restoreSortMode();

    renderOrder();

})();
