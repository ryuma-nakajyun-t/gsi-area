(() => {
    const dialog = document.querySelector("#navigation-loading-dialog");
    if (!(dialog instanceof HTMLDialogElement)) {
        return;
    }

    const delay = 500;
    let timerId;

    const isDownload = (url) =>
        /\.(csv|sql|zip)$/i.test(url.pathname)
        || ["/generate", "/weather/download", "/weather/national/download", "/weather/downloads/file"]
            .includes(url.pathname);

    const startLoadingTimer = () => {
        if (timerId !== undefined || dialog.open) {
            return;
        }
        timerId = window.setTimeout(() => {
            timerId = undefined;
            if (!document.hidden) {
                dialog.showModal();
            }
        }, delay);
    };

    const resetLoadingDialog = () => {
        if (timerId !== undefined) {
            window.clearTimeout(timerId);
            timerId = undefined;
        }
        if (dialog.open) {
            dialog.close();
        }
    };

    document.addEventListener("click", (event) => {
        if (!(event.target instanceof Element) || event.defaultPrevented
            || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
            return;
        }

        const link = event.target.closest("a[href]");
        if (!link || link.hasAttribute("download")
            || (link.target && link.target !== "_self")) {
            return;
        }

        const url = new URL(link.href, window.location.href);
        if (url.origin !== window.location.origin || isDownload(url)
            || (url.pathname === window.location.pathname
                && url.search === window.location.search
                && (url.hash || window.location.hash))) {
            return;
        }

        startLoadingTimer();
    });

    document.addEventListener("submit", (event) => {
        if (!(event.target instanceof HTMLFormElement) || event.defaultPrevented) {
            return;
        }

        const form = event.target;
        const target = event.submitter?.getAttribute("formtarget") || form.target;
        const action = event.submitter?.getAttribute("formaction") || form.action;
        const url = new URL(action, window.location.href);
        if ((target && target !== "_self")
            || url.origin !== window.location.origin
            || isDownload(url)) {
            return;
        }

        startLoadingTimer();
    });

    window.addEventListener("pageshow", resetLoadingDialog);
    window.addEventListener("pagehide", resetLoadingDialog);
})();
