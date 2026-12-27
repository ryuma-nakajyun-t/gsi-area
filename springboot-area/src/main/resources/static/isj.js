const clock = document.getElementById("current-clock");
const date = document.getElementById("current-date");
const searchForm = document.querySelector(".search-form");
const searchScrollKey = "isj-search-scroll-y";

if ("scrollRestoration" in history) {
    history.scrollRestoration = "manual";
}

if (searchForm) {
    searchForm.addEventListener("submit", () => {
        sessionStorage.setItem(searchScrollKey, String(window.scrollY));
    });

    const restoreSearchScroll = () => {
        const savedScrollY = sessionStorage.getItem(searchScrollKey);
        if (savedScrollY === null) {
            return;
        }
        sessionStorage.removeItem(searchScrollKey);
        window.requestAnimationFrame(() => {
            window.scrollTo({
                top: Number(savedScrollY),
                left: window.scrollX,
                behavior: "auto"
            });
        });
    };

    window.addEventListener("load", restoreSearchScroll);
    window.addEventListener("pageshow", restoreSearchScroll);
}

if (clock && date) {
    const timeFormatter = new Intl.DateTimeFormat("ja-JP", {
        timeZone: "Asia/Tokyo",
        hour: "2-digit",
        minute: "2-digit",
        second: "2-digit",
        hourCycle: "h23"
    });
    const dateFormatter = new Intl.DateTimeFormat("ja-JP", {
        timeZone: "Asia/Tokyo",
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        weekday: "short"
    });

    const updateClock = () => {
        const now = new Date();
        clock.textContent = timeFormatter.format(now);
        date.textContent = dateFormatter.format(now);
    };

    updateClock();
    window.setInterval(updateClock, 1000);
}

for (const form of document.querySelectorAll(".isj-form")) {
    const submitButton = form.querySelector('button[type="submit"]');
    const requiredFields = Array.from(form.querySelectorAll(":required"));
    if (!submitButton || requiredFields.length === 0) {
        continue;
    }

    const updateSubmitState = () => {
        submitButton.disabled = requiredFields.some((field) => !field.validity.valid);
    };

    form.addEventListener("input", updateSubmitState);
    form.addEventListener("change", updateSubmitState);
    updateSubmitState();
}

const downloadForm = document.getElementById("download-form");
const generateUrlsButton = document.getElementById("generate-download-urls");

if (downloadForm && generateUrlsButton) {
    const sourceUrls = document.getElementById("sourceUrls");
    const yearSelect = document.getElementById("urlSurveyYear");
    const levelSelect = document.getElementById("urlLevel");
    const prefectureInput = document.getElementById("urlPrefectureCode");
    const destinationInput = document.getElementById("destinationSubdirectory");
    const urlGenerationStatus = document.getElementById("url-generation-status");
    const generatedUrlList = document.getElementById("generated-url-list");
    const startButton = document.getElementById("start-download");
    const progressPanel = document.getElementById("download-progress-panel");
    const progressBar = document.getElementById("download-progress");
    const progressPercent = document.getElementById("download-progress-percent");
    const progressMessage = document.getElementById("download-progress-message");
    const downloadErrors = document.getElementById("download-errors");
    const reloadButton = document.getElementById("reload-isj-page");
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
    const maximumFiles = 20;
    let generatedUrls = [];

    const parseResponse = async (response) => {
        let body;
        try {
            body = await response.json();
        } catch {
            throw new Error(`サーバー応答を読み取れませんでした（HTTP ${response.status}）。`);
        }
        if (!response.ok) {
            throw new Error(body.message || `リクエストに失敗しました（HTTP ${response.status}）。`);
        }
        return body;
    };

    const showGenerationError = (message) => {
        urlGenerationStatus.textContent = message;
        urlGenerationStatus.classList.add("error-text");
    };

    generateUrlsButton.addEventListener("click", async () => {
        const parameters = new URLSearchParams({
            surveyYear: yearSelect.value,
            level: levelSelect.value,
            prefectureCode: prefectureInput.value.trim()
        });
        generateUrlsButton.disabled = true;
        urlGenerationStatus.classList.remove("error-text");
        urlGenerationStatus.textContent = "公式サイトからURLを取得しています…";
        generatedUrlList.replaceChildren();
        try {
            const response = await fetch(`/isj/download-urls?${parameters.toString()}`);
            const files = await parseResponse(response);
            generatedUrls = files.map((file) => file.url);
            sourceUrls.value = generatedUrls.join("\n");
            urlGenerationStatus.textContent = files.length === 0
                ? "選択条件に一致するZIPファイルはありません。"
                : `${files.length}件のURLを取得しました。`
                    + (files.length > maximumFiles
                        ? ` 一度に取得できるのは最大${maximumFiles}件です。`
                        : "");
            for (const file of files) {
                const item = document.createElement("li");
                const link = document.createElement("a");
                link.href = file.url;
                link.textContent = `${file.fileName} — ${file.url}`;
                item.append(link);
                generatedUrlList.append(item);
            }
            sourceUrls.dispatchEvent(new Event("input", { bubbles: true }));
        } catch (error) {
            showGenerationError(error.message);
        } finally {
            generateUrlsButton.disabled = false;
        }
    });

    for (const selection of [yearSelect, levelSelect, prefectureInput]) {
        selection.addEventListener("change", () => {
            const currentUrls = sourceUrls.value.split(/\r?\n/).map((url) => url.trim());
            if (generatedUrls.some((url) => currentUrls.includes(url))) {
                sourceUrls.value = "";
                sourceUrls.dispatchEvent(new Event("input", { bubbles: true }));
            }
            generatedUrls = [];
            generatedUrlList.replaceChildren();
            urlGenerationStatus.textContent = "";
            urlGenerationStatus.classList.remove("error-text");
        });
    }

    const showJobStatus = (status) => {
        progressBar.value = status.percentage;
        progressBar.setAttribute("aria-valuenow", String(status.percentage));
        progressPercent.textContent = `${status.percentage}%`;
        progressMessage.textContent = status.currentFile
            ? `${status.message} ${status.currentFile}`
            : status.message;
        downloadErrors.replaceChildren();
        for (const error of status.errors) {
            const item = document.createElement("li");
            item.textContent = error;
            downloadErrors.append(item);
        }
    };

    const pollJob = async (jobId) => {
        while (true) {
            const response = await fetch(`/isj/download-jobs/${encodeURIComponent(jobId)}`);
            const status = await parseResponse(response);
            showJobStatus(status);
            if (["COMPLETED", "COMPLETED_WITH_ERRORS", "FAILED"].includes(status.state)) {
                startButton.disabled = false;
                generateUrlsButton.disabled = false;
                reloadButton.hidden = false;
                return;
            }
            await new Promise((resolve) => window.setTimeout(resolve, 900));
        }
    };

    downloadForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        const urls = sourceUrls.value.split(/\r?\n/).map((url) => url.trim()).filter(Boolean);
        if (urls.length === 0 || urls.length > maximumFiles) {
            progressPanel.hidden = false;
            progressMessage.textContent = `ZIP URLは1～${maximumFiles}件で入力してください。`;
            return;
        }
        if (!csrfToken || !csrfHeader) {
            progressPanel.hidden = false;
            progressMessage.textContent = "セキュリティトークンを取得できません。ページを再読み込みしてください。";
            reloadButton.hidden = false;
            return;
        }

        startButton.disabled = true;
        generateUrlsButton.disabled = true;
        reloadButton.hidden = true;
        progressPanel.hidden = false;
        progressBar.value = 0;
        progressPercent.textContent = "0%";
        progressMessage.textContent = "ダウンロードを開始しています。";
        downloadErrors.replaceChildren();
        try {
            const response = await fetch("/isj/download-jobs", {
                method: "POST",
                headers: {
                    "Content-Type": "application/json",
                    [csrfHeader]: csrfToken
                },
                body: JSON.stringify({
                    sourceUrls: urls,
                    surveyYear: yearSelect.value,
                    level: levelSelect.value,
                    prefectureCode: prefectureInput.value.trim(),
                    destinationSubdirectory: destinationInput.value.trim()
                })
            });
            const job = await parseResponse(response);
            await pollJob(job.id);
        } catch (error) {
            progressMessage.textContent = error.message;
            startButton.disabled = false;
            generateUrlsButton.disabled = false;
            reloadButton.hidden = false;
        }
    });

    reloadButton.addEventListener("click", () => window.location.reload());
}

for (const table of document.querySelectorAll(".isj-table")) {
    const tbody = table.tBodies[0];
    if (!tbody) {
        continue;
    }

    for (const header of table.querySelectorAll("thead th")) {
        const button = header.querySelector(".sort-button");
        if (!button) {
            continue;
        }

        button.addEventListener("click", () => {
            const columnIndex = header.cellIndex;
            const direction = header.getAttribute("aria-sort") === "ascending"
                ? "descending"
                : "ascending";
            const multiplier = direction === "ascending" ? 1 : -1;
            const rows = Array.from(tbody.rows)
                .filter((row) => row.cells.length === table.rows[0].cells.length);
            const isNumeric = button.dataset.sort === "number";

            rows.sort((left, right) => {
                const leftValue = left.cells[columnIndex].textContent.trim();
                const rightValue = right.cells[columnIndex].textContent.trim();
                if (isNumeric) {
                    return (Number(leftValue) - Number(rightValue)) * multiplier;
                }
                return leftValue.localeCompare(rightValue, "ja", {
                    numeric: true,
                    sensitivity: "base"
                }) * multiplier;
            });

            for (const otherHeader of table.querySelectorAll("thead th")) {
                otherHeader.removeAttribute("aria-sort");
            }
            header.setAttribute("aria-sort", direction);
            rows.forEach((row) => tbody.append(row));
        });
    }
}
