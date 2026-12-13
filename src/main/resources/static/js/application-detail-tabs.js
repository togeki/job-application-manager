(() => {

    const tabs = [
        ...document.querySelectorAll(
            "[data-detail-tab]")
    ];

    const panels = [
        ...document.querySelectorAll(
            "[data-detail-panel]")
    ];

    if (tabs.length === 0 || panels.length === 0) {

        return;
    }

    // Valid tab names
    const validTabs = new Set(
        tabs.map(tab => tab.dataset.detailTab)
    );

    // Activate a tab without rebuilding existing DOM elements
    function activateTab(name, updateUrl = true) {

        const activeName =
            validTabs.has(name)
                ? name
                : "selection";

        tabs.forEach(tab => {

            const active =
                tab.dataset.detailTab === activeName;

            tab.setAttribute(
                "aria-selected",
                String(active));

            tab.tabIndex = active ? 0 : -1;

        });

        panels.forEach(panel => {

            panel.hidden =
                panel.dataset.detailPanel !== activeName;

        });

        // Preserve the selected tab in the URL
        if (updateUrl) {

            const url =
                new URL(window.location.href);

            url.hash =
                activeName === "selection"
                    ? ""
                    : activeName;

            window.history.replaceState(
                window.history.state,
                "",
                url
            );
        }
    }

    // Switch tabs with a mouse or touch
    tabs.forEach(tab => {

        tab.addEventListener("click", () => {

            activateTab(
                tab.dataset.detailTab);
        });

    });

    // Support keyboard navigation
    tabs.forEach((tab, index) => {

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

            const nextTab = tabs[nextIndex];

            activateTab(
                nextTab.dataset.detailTab);

            nextTab.focus();

        });

    });

    // Restore the selected tab from the URL
    function restoreTab() {

        const name =
            window.location.hash.slice(1);

        activateTab(name, false);
    }

    window.addEventListener(
        "hashchange",
        restoreTab
    );

    // Keep selection visible when a form has validation errors
    const validationDialog =
        document.querySelector(
            'dialog[data-open="true"]');

    if (validationDialog) {

        activateTab(
            validationDialog.dataset.detailTarget
                || "selection"
        );

    } else {

        restoreTab();
    }

})();
