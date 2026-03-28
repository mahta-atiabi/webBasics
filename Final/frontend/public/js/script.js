document.addEventListener("DOMContentLoaded", () => {
    const form = document.getElementById("recommendation-form");
    const genreSelect = document.getElementById("genre");
    const levelSelect = document.getElementById("level");
    const recommendButton = document.getElementById("recommendButton");

    function checkForm() {
        if (genreSelect.value && levelSelect.value) {
            recommendButton.disabled = false;
        } else {
            recommendButton.disabled = true;
        }
    }


    genreSelect.addEventListener("change", checkForm);
    levelSelect.addEventListener("change", checkForm);

    form.addEventListener("submit", (e) => {
        e.preventDefault();

        const genre = genreSelect.value;
        const level = levelSelect.value;

        if (!genre || !level) {
            alert("Please select both genre and level.");
            return;
        }

        window.location.href = `recommendations.html?genre=${encodeURIComponent(genre)}&level=${encodeURIComponent(level)}`;
    });
});
