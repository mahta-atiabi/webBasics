document.addEventListener("DOMContentLoaded", () => {
    const list = document.getElementById("recommendationList");
    const title = document.getElementById("recommendationTitle");

    const params = new URLSearchParams(window.location.search);
    const genre = params.get("genre");
    const level = params.get("level");

    if (!genre || !level) {
        title.textContent = "Missing selection.";
        return;
    }

    title.textContent = `Recommendations for a ${level} reader who enjoys ${genre} books:`;

    fetch(`http://localhost:3000/books?genre=${genre}&level=${level}`)
        .then(res => res.json())
        .then(books => {
            list.innerHTML = '';
            if (books.length === 0) {
                list.innerHTML = "<li>No books found.</li>";
                return;
            }
            books.forEach(book => {
                const coverPath = book.cover ? book.cover.replace("public/", "") : "covers/default.jpg";

                const li = document.createElement("li");
                li.innerHTML = `
                    <div class="book-item">
                        <img src="../${coverPath}" alt="${book.title} cover" class="book-cover">
                        <div>
                            <a href="bookDetails.html?id=${book.id}" class="book-title">${book.title}</a>
                            <p><strong>Genre:</strong> ${book.genre}, <strong>Level:</strong> ${book.level}</p>
                        </div>
                    </div>
                `;
                list.appendChild(li);
            });
        })
        .catch(err => {
            list.innerHTML = `<li>Error loading recommendations: ${err.message}</li>`;
        });
});
