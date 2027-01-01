const regionSelect = document.querySelector("#regionId");
const stationSelect = document.querySelector("#stationId");
const selectedStationInput = document.querySelector("#selectedStationId");

async function loadStations(regionId, selectedStationId) {
    stationSelect.replaceChildren(new Option("観測所を読み込み中...", ""));
    stationSelect.disabled = true;
    if (!regionId) {
        stationSelect.replaceChildren(new Option("先に地域を選択してください", ""));
        return;
    }

    try {
        const response = await fetch(
            `/weather/national/regions/${encodeURIComponent(regionId)}/stations`);
        if (!response.ok) {
            throw new Error("station list request failed");
        }
        const stations = await response.json();
        stationSelect.replaceChildren(new Option("観測所を選択", ""));
        for (const station of stations) {
            const option = new Option(station.name, station.id);
            option.selected = station.id === selectedStationId;
            stationSelect.add(option);
        }
        stationSelect.disabled = stations.length === 0;
        if (stations.length === 0) {
            stationSelect.replaceChildren(new Option("利用可能な観測所がありません", ""));
        }
    } catch {
        stationSelect.replaceChildren(new Option("観測所を取得できませんでした", ""));
        stationSelect.disabled = true;
    }
}

regionSelect.addEventListener("change", () => loadStations(regionSelect.value, ""));

if (regionSelect.value) {
    loadStations(regionSelect.value, selectedStationInput.value);
}

const uploadRegionSelect = document.querySelector("#uploadRegionId");
const uploadStationSelect = document.querySelector("#uploadStationId");

async function loadUploadStations(regionId) {
    if (!uploadRegionSelect || !uploadStationSelect) {
        return;
    }
    uploadStationSelect.replaceChildren(new Option("観測所を読み込み中...", ""));
    uploadStationSelect.disabled = true;
    if (!regionId) {
        uploadStationSelect.replaceChildren(new Option("先に地域を選択してください", ""));
        return;
    }
    try {
        const response = await fetch(
            `/weather/national/regions/${encodeURIComponent(regionId)}/stations`);
        if (!response.ok) {
            throw new Error("station list request failed");
        }
        const stations = await response.json();
        uploadStationSelect.replaceChildren(new Option("観測所を選択", ""));
        for (const station of stations) {
            uploadStationSelect.add(new Option(station.name, station.id));
        }
        uploadStationSelect.disabled = stations.length === 0;
    } catch {
        uploadStationSelect.replaceChildren(new Option("観測所を取得できませんでした", ""));
    }
}

if (uploadRegionSelect) {
    uploadRegionSelect.addEventListener("change", () =>
        loadUploadStations(uploadRegionSelect.value));
}
