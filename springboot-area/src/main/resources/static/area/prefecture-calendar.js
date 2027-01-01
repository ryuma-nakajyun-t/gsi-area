(() => {
    const dialog = document.querySelector("#date-picker-dialog");
    const openButton = document.querySelector("#open-calendar");
    const cancelButton = document.querySelector("#cancel-calendar");
    const todayButton = document.querySelector("#today-button");
    const previousMonthButton = document.querySelector("#previous-month");
    const nextMonthButton = document.querySelector("#next-month");
    const monthTitle = document.querySelector("#calendar-month-title");
    const daysContainer = document.querySelector("#calendar-days");
    const selectedDateOutput = document.querySelector("#selected-date");

    if (!(dialog instanceof HTMLDialogElement)
        || !(openButton instanceof HTMLButtonElement)
        || !(cancelButton instanceof HTMLButtonElement)
        || !(todayButton instanceof HTMLButtonElement)
        || !(previousMonthButton instanceof HTMLButtonElement)
        || !(nextMonthButton instanceof HTMLButtonElement)
        || !(monthTitle instanceof HTMLElement)
        || !(daysContainer instanceof HTMLTableSectionElement)
        || !(selectedDateOutput instanceof HTMLOutputElement)) {
        return;
    }

    const monthFormatter = new Intl.DateTimeFormat("ja-JP", {
        year: "numeric",
        month: "long"
    });
    const dateFormatter = new Intl.DateTimeFormat("ja-JP", {
        dateStyle: "long"
    });
    const today = new Date();
    let selectedDate = null;
    let focusedDate = new Date(today.getFullYear(), today.getMonth(), today.getDate());
    let visibleMonth = new Date(today.getFullYear(), today.getMonth(), 1);

    const isSameDate = (left, right) =>
        left.getFullYear() === right.getFullYear()
        && left.getMonth() === right.getMonth()
        && left.getDate() === right.getDate();

    const dateKey = (date) =>
        `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;

    const createDayCell = (day) => {
        const cell = document.createElement("td");
        const button = document.createElement("button");
        const date = new Date(visibleMonth.getFullYear(), visibleMonth.getMonth(), day);

        button.type = "button";
        button.className = "calendar-day";
        button.dataset.date = dateKey(date);
        button.textContent = String(day);
        button.setAttribute("aria-label", dateFormatter.format(date));
        button.setAttribute("aria-pressed", String(selectedDate !== null && isSameDate(date, selectedDate)));
        button.tabIndex = isSameDate(date, focusedDate) ? 0 : -1;
        if (isSameDate(date, today)) {
            button.setAttribute("aria-current", "date");
        }

        cell.append(button);
        return cell;
    };

    const renderCalendar = (focusDay = false) => {
        const year = visibleMonth.getFullYear();
        const month = visibleMonth.getMonth();
        const firstWeekday = new Date(year, month, 1).getDay();
        const daysInMonth = new Date(year, month + 1, 0).getDate();
        const totalCells = Math.ceil((firstWeekday + daysInMonth) / 7) * 7;
        const rows = [];

        monthTitle.textContent = monthFormatter.format(visibleMonth);
        for (let index = 0; index < totalCells; index++) {
            if (index % 7 === 0) {
                rows.push(document.createElement("tr"));
            }
            const day = index - firstWeekday + 1;
            rows[rows.length - 1].append(
                day > 0 && day <= daysInMonth
                    ? createDayCell(day)
                    : document.createElement("td")
            );
        }
        daysContainer.replaceChildren(...rows);

        if (focusDay) {
            const focusTarget = daysContainer.querySelector(`[data-date="${dateKey(focusedDate)}"]`);
            focusTarget?.focus();
        }
    };

    const moveFocus = (days) => {
        focusedDate = new Date(
            focusedDate.getFullYear(),
            focusedDate.getMonth(),
            focusedDate.getDate() + days
        );
        visibleMonth = new Date(focusedDate.getFullYear(), focusedDate.getMonth(), 1);
        renderCalendar(true);
    };

    const changeMonth = (offset) => {
        const year = visibleMonth.getFullYear();
        const month = visibleMonth.getMonth() + offset;
        const targetMonth = new Date(year, month, 1);
        const day = Math.min(
            focusedDate.getDate(),
            new Date(targetMonth.getFullYear(), targetMonth.getMonth() + 1, 0).getDate()
        );
        visibleMonth = targetMonth;
        focusedDate = new Date(targetMonth.getFullYear(), targetMonth.getMonth(), day);
        renderCalendar(true);
    };

    openButton.addEventListener("click", () => {
        const initialDate = selectedDate || today;
        focusedDate = new Date(initialDate.getFullYear(), initialDate.getMonth(), initialDate.getDate());
        visibleMonth = new Date(focusedDate.getFullYear(), focusedDate.getMonth(), 1);
        renderCalendar();
        dialog.showModal();
        daysContainer.querySelector(`[data-date="${dateKey(focusedDate)}"]`)?.focus();
    });

    cancelButton.addEventListener("click", () => dialog.close());
    previousMonthButton.addEventListener("click", () => changeMonth(-1));
    nextMonthButton.addEventListener("click", () => changeMonth(1));

    todayButton.addEventListener("click", () => {
        focusedDate = new Date(today.getFullYear(), today.getMonth(), today.getDate());
        visibleMonth = new Date(today.getFullYear(), today.getMonth(), 1);
        renderCalendar(true);
    });

    daysContainer.addEventListener("click", (event) => {
        if (!(event.target instanceof HTMLButtonElement) || !event.target.dataset.date) {
            return;
        }

        const [year, month, day] = event.target.dataset.date.split("-").map(Number);
        selectedDate = new Date(year, month - 1, day);
        selectedDateOutput.value = dateFormatter.format(selectedDate);
        selectedDateOutput.textContent = selectedDateOutput.value;
        dialog.close();
    });

    daysContainer.addEventListener("keydown", (event) => {
        const movement = {
            ArrowLeft: -1,
            ArrowRight: 1,
            ArrowUp: -7,
            ArrowDown: 7
        }[event.key];
        if (movement === undefined) {
            return;
        }
        event.preventDefault();
        moveFocus(movement);
    });
})();
