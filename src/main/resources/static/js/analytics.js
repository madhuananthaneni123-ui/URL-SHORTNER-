document.addEventListener("DOMContentLoaded", () => {
    const dataEl = document.getElementById("analytics-data");
    if (!dataEl) {
        return;
    }

    const palette = [
        "#4f46e5",
        "#06b6d4",
        "#10b981",
        "#f59e0b",
        "#ef4444",
        "#8b5cf6",
        "#ec4899",
        "#64748b"
    ];

    const shortCode = dataEl.dataset.shortCode;
    const days = dataEl.dataset.days || "14";

    fetch(`/api/links/${encodeURIComponent(shortCode)}/analytics?days=${encodeURIComponent(days)}`)
        .then((response) => {
            if (!response.ok) {
                throw new Error("Failed to load analytics data");
            }
            return response.json();
        })
        .then((analytics) => {
            renderDateChart(analytics.clicksByDate);
            renderDeviceChart(analytics.clicksByDevice, palette);
            renderHorizontalBarChart("clicksByCountryChart", "countryEmptyState", analytics.clicksByCountry, palette);
            renderHorizontalBarChart("topReferrersChart", "referrerEmptyState", analytics.topReferrers, palette);
        })
        .catch((err) => {
            console.error("Analytics chart error:", err);
        });
});

function renderDateChart(series) {
    const canvas = document.getElementById("clicksByDateChart");
    if (!canvas || !series) {
        return;
    }
    new Chart(canvas, {
        type: "line",
        data: {
            labels: series.labels,
            datasets: [{
                label: "Clicks",
                data: series.values,
                borderColor: "#4f46e5",
                backgroundColor: "rgba(79, 70, 229, 0.12)",
                borderWidth: 2.5,
                tension: 0.35,
                fill: true,
                pointRadius: 3.5,
                pointHoverRadius: 5,
                pointBackgroundColor: "#4f46e5"
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: { display: false }
            },
            scales: {
                y: {
                    beginAtZero: true,
                    ticks: { precision: 0 }
                },
                x: {
                    grid: { display: false }
                }
            }
        }
    });
}

function renderDeviceChart(series, palette) {
    const canvas = document.getElementById("clicksByDeviceChart");
    const emptyMsg = document.getElementById("deviceEmptyState");
    if (!canvas || !series || series.labels.length === 0) {
        if (canvas) canvas.classList.add("d-none");
        if (emptyMsg) emptyMsg.classList.remove("d-none");
        return;
    }
    new Chart(canvas, {
        type: "doughnut",
        data: {
            labels: series.labels,
            datasets: [{
                data: series.values,
                backgroundColor: palette.slice(0, series.labels.length),
                borderWidth: 2,
                borderColor: "#ffffff"
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            cutout: "62%",
            plugins: {
                legend: {
                    position: "bottom",
                    labels: { padding: 14, usePointStyle: true }
                }
            }
        }
    });
}

function renderHorizontalBarChart(canvasId, emptyId, series, palette) {
    const canvas = document.getElementById(canvasId);
    const emptyMsg = document.getElementById(emptyId);
    if (!canvas || !series || series.labels.length === 0) {
        if (canvas) canvas.classList.add("d-none");
        if (emptyMsg) emptyMsg.classList.remove("d-none");
        return;
    }
    new Chart(canvas, {
        type: "bar",
        data: {
            labels: series.labels,
            datasets: [{
                label: "Clicks",
                data: series.values,
                backgroundColor: palette.slice(0, series.labels.length),
                borderRadius: 6
            }]
        },
        options: {
            indexAxis: "y",
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: { display: false }
            },
            scales: {
                x: {
                    beginAtZero: true,
                    ticks: { precision: 0 }
                },
                y: {
                    grid: { display: false }
                }
            }
        }
    });
}

function copyText(text, buttonEl) {
    navigator.clipboard.writeText(text).then(() => {
        if (!buttonEl) return;
        const original = buttonEl.innerHTML;
        buttonEl.innerHTML = '<i class="bi bi-check2"></i> Copied';
        buttonEl.classList.add("btn-success");
        buttonEl.classList.remove("btn-outline-secondary");
        setTimeout(() => {
            buttonEl.innerHTML = original;
            buttonEl.classList.remove("btn-success");
            buttonEl.classList.add("btn-outline-secondary");
        }, 1600);
    }).catch(() => {
        prompt("Copy this short link:", text);
    });
}
