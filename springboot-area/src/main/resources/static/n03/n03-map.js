const prefectureSelect = document.getElementById("prefecture");
const boundaryMap = document.getElementById("boundary-map");
const mapStatus = document.getElementById("map-status");
const svgNamespace = "http://www.w3.org/2000/svg";

if (prefectureSelect && boundaryMap && mapStatus && prefectureSelect.options.length > 0) {
    prefectureSelect.addEventListener("change", loadBoundaries);
    loadBoundaries();
}

async function loadBoundaries() {
    prefectureSelect.disabled = true;
    mapStatus.textContent = "境界データを読み込んでいます...";
    boundaryMap.replaceChildren();

    try {
        const response = await fetch(`/api/n03/${prefectureSelect.value}`);
        if (!response.ok) {
            throw new Error(`境界データを取得できませんでした (HTTP ${response.status})`);
        }

        const featureCollection = await response.json();
        renderBoundaries(featureCollection);
        mapStatus.textContent = `${prefectureSelect.selectedOptions[0].textContent}の境界を表示しています。`;
    } catch (error) {
        mapStatus.textContent = error.message;
    } finally {
        prefectureSelect.disabled = false;
    }
}

function renderBoundaries(featureCollection) {
    const features = featureCollection.features;
    if (features.length === 0) {
        mapStatus.textContent = "選択した都道府県の境界データがありません。";
        return;
    }

    const bounds = {
        minLongitude: Infinity,
        maxLongitude: -Infinity,
        minLatitude: Infinity,
        maxLatitude: -Infinity
    };
    for (const feature of features) {
        collectBounds(feature.geometry.coordinates, bounds);
    }

    const padding = 12;
    const scale = Math.min(
        (960 - padding * 2) / Math.max(bounds.maxLongitude - bounds.minLongitude, 0.000001),
        (640 - padding * 2) / Math.max(bounds.maxLatitude - bounds.minLatitude, 0.000001)
    );
    const horizontalOffset = (960 - (bounds.maxLongitude - bounds.minLongitude) * scale) / 2;
    const verticalOffset = (640 - (bounds.maxLatitude - bounds.minLatitude) * scale) / 2;

    for (const feature of features) {
        const path = document.createElementNS(svgNamespace, "path");
        path.setAttribute("d", geometryPath(feature.geometry, (longitude, latitude) => [
            horizontalOffset + (longitude - bounds.minLongitude) * scale,
            verticalOffset + (bounds.maxLatitude - latitude) * scale
        ]));
        path.setAttribute("class", "boundary");
        path.setAttribute("fill-rule", "evenodd");
        path.setAttribute("aria-label", feature.properties.name);

        const title = document.createElementNS(svgNamespace, "title");
        title.textContent = `${feature.properties.name} (${feature.properties.administrativeAreaCode})`;
        path.append(title);
        boundaryMap.append(path);
    }
}

function collectBounds(coordinates, bounds) {
    if (typeof coordinates[0] === "number") {
        const [longitude, latitude] = coordinates;
        bounds.minLongitude = Math.min(bounds.minLongitude, longitude);
        bounds.maxLongitude = Math.max(bounds.maxLongitude, longitude);
        bounds.minLatitude = Math.min(bounds.minLatitude, latitude);
        bounds.maxLatitude = Math.max(bounds.maxLatitude, latitude);
        return;
    }

    for (const coordinate of coordinates) {
        collectBounds(coordinate, bounds);
    }
}

function geometryPath(geometry, project) {
    const polygons = geometry.type === "Polygon"
        ? [geometry.coordinates]
        : geometry.coordinates;

    return polygons.flatMap((rings) => rings.map((ring) => {
        const points = ring.map(([longitude, latitude]) => {
            const [x, y] = project(longitude, latitude);
            return `${x.toFixed(2)} ${y.toFixed(2)}`;
        });
        return `M${points.join(" L")} Z`;
    })).join(" ");
}
