document.addEventListener("DOMContentLoaded", () => {

    console.log("✅ upload.js loaded");

    const form = document.getElementById("uploadForm");
    const submitBtn = form?.querySelector("button[type='submit']");
    const downloadBtn = document.getElementById("downloadExcelBtn");
    const loader = document.getElementById("loader");

    if (!form) {
        console.error("❌ uploadForm not found");
        return;
    }

    let cachedPayload = null;
    let cachedMinConfidence = "0.0";
    let cachedIsZip = false;
    let isProcessing = false;

    // ================= SUBMIT =================
    form.addEventListener("submit", async (e) => {
        e.preventDefault();

        if (isProcessing) return;
        isProcessing = true;
        submitBtn.disabled = true;
        loader?.classList.remove("d-none");

        try {
            const filesInput = document.getElementById("files");
            const minConfidence =
                document.getElementById("minConfidence")?.value || "0.0";

            if (!filesInput || filesInput.files.length === 0) {
                throw new Error("Please select resume files");
            }

            const formData = new FormData();

            // ================= JD =================
            const jdType =
                document.querySelector('input[name="jdType"]:checked')?.value;

            if (!jdType) {
                throw new Error("Please select Job Description type");
            }

            if (jdType === "text") {
                const jdText = document.getElementById("jdText")?.value;
                if (!jdText?.trim()) {
                    throw new Error("Please paste Job Description text");
                }
                formData.append("jd", jdText);
            } else {
                const jdFile = document.getElementById("jdFile")?.files[0];
                if (!jdFile) {
                    throw new Error("Please upload JD TXT file");
                }
                formData.append("jdFile", jdFile);
            }

            // ================= FILE FLOW =================
            let previewUrl;

            if (
                filesInput.files.length === 1 &&
                filesInput.files[0].name.toLowerCase().endsWith(".zip")
            ) {
                formData.append("file", filesInput.files[0]);
                previewUrl =
                    `/api/v1/process/preview-zip?minConfidence=${minConfidence}`;
                cachedIsZip = true;
            } else {
                for (let file of filesInput.files) {
                    if (!file.name.toLowerCase().endsWith(".pdf")) {
                        throw new Error("Only PDF files are allowed");
                    }
                    formData.append("files", file);
                }
                previewUrl =
                    `/api/v1/process/preview?minConfidence=${minConfidence}`;
                cachedIsZip = false;
            }

            // 🔥 Cache safe clone
            cachedPayload = cloneFormData(formData);
            cachedMinConfidence = minConfidence;

            // ================= PREVIEW =================
            await submitForPreview(previewUrl, formData);

        } catch (err) {
            console.error(err);
            alert(err.message || "Failed to process resumes");
            cachedPayload = null; // ❗ reset on failure
        } finally {
            isProcessing = false;
            submitBtn.disabled = false;
            loader?.classList.add("d-none");
        }
    });

    // ================= DOWNLOAD =================
    downloadBtn?.addEventListener("click", async () => {

        if (!cachedPayload) {
            alert("Please process resumes first");
            return;
        }

        const downloadUrl = cachedIsZip
            ? `/api/v1/process/upload-zip?minConfidence=${cachedMinConfidence}`
            : `/api/v1/process/upload?minConfidence=${cachedMinConfidence}`;

        await downloadExcel(downloadUrl, cloneFormData(cachedPayload));
    });
});


// ================= PREVIEW =================
async function submitForPreview(url, formData) {

    const response = await fetch(url, {
        method: "POST",
        headers: { "X-API-KEY": "abcd-123" },
        body: formData
    });

    if (!response.ok) {
        throw new Error("Preview failed");
    }

    const data = await response.json();
    renderTable(data.results);

    document.getElementById("resultsSection")
        ?.classList.remove("d-none");
}


// ================= DOWNLOAD =================
async function downloadExcel(url, formData) {

    const response = await fetch(url, {
        method: "POST",
        headers: { "X-API-KEY": "abcd-123" },
        body: formData
    });

    if (!response.ok) {
        alert("Excel download failed");
        return;
    }

    const blob = await response.blob();
    const link = document.createElement("a");
    link.href = URL.createObjectURL(blob);
    link.download = "ranked_candidates.xlsx";
    document.body.appendChild(link);
    link.click();
    link.remove();
}


// ================= TABLE =================
function renderTable(results) {

    const tbody = document.getElementById("resultsTableBody");
    tbody.innerHTML = "";

    results.forEach((c, i) => {
        const row = document.createElement("tr");
        row.innerHTML = `
            <td>${i + 1}</td>
            <td>${c.name || "-"}</td>
            <td>${c.email || "-"}</td>
            <td>${c.phone || "-"}</td>
            <td>${c.overallScore ?? 0}</td>
            <td>${c.confidence ? (c.confidence * 100).toFixed(1) + "%" : "0%"}</td>
            <td>${formatRecommendationAsBullets(c.recommendation)}</td>
        `;
        tbody.appendChild(row);
    });
}


// ================= RECOMMENDATION FORMAT =================
function formatRecommendationAsBullets(text) {
    if (!text) return "-";

    const points = text
        .split(/(?<=\.)\s+/)
        .map(p => p.trim())
        .filter(p => p.length > 5);

    if (points.length === 0) return text;

    return `
        <ul class="mb-0 ps-3">
            ${points.map(p => `<li>${p}</li>`).join("")}
        </ul>
    `;
}


// ================= UTIL =================
function cloneFormData(fd) {
    const clone = new FormData();
    for (const [key, value] of fd.entries()) {
        clone.append(key, value);
    }
    return clone;
}