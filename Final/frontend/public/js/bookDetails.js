
document.addEventListener("DOMContentLoaded", () => {
    const params = new URLSearchParams(window.location.search);
    const bookId = params.get("id");

    if (!bookId) {
        showError("Book ID is missing.");
        return;
    }

    fetch(`http://localhost:3000/books/${bookId}`)
        .then(res => {
            if (!res.ok) throw new Error("Book not found");
            return res.json();
        })
        .then(book => {
            document.getElementById("bookTitleHeader").textContent = book.title;
            document.getElementById("bookCover").src = `http://localhost:3000/${book.cover || 'covers/default.jpg'}`;
            document.getElementById("bookCover").alt = `${book.title} cover`;
            document.getElementById("bookGenre").textContent = book.genre;
            document.getElementById("bookLevel").textContent = book.level;
            document.getElementById("bookDescription").textContent = book.description || "No description available.";
            document.getElementById("authorName").textContent = book.author_name || 'Unknown';
            document.getElementById("authorNationality").textContent = book.nationality || 'Unknown';
            document.getElementById("authorDescription").textContent = book.author_description || 'No biography available.';

            return fetch('http://localhost:3000/lists');
        })
        .then(res => res.json())
        .then(data => {
            const lists = Array.isArray(data) ? data : data.lists;
            const listSelect = document.getElementById("listSelect");
            if (!listSelect) throw new Error("List select element not found.");

            lists.forEach(list => {
                const option = document.createElement("option");
                option.value = list.id;
                option.textContent = list.name;
                listSelect.appendChild(option);
            });

            document.getElementById("addToListButton").addEventListener("click", () => {
                const selectedListId = listSelect.value;
                if (!selectedListId || selectedListId === "Select list") return;

                fetch(`http://localhost:3000/lists/${selectedListId}/books/${bookId}`, {
                    method: "POST"
                })
                    .then(res => {
                        if (!res.ok) throw new Error("Failed to add book to list");
                        showError("Book added to list!", false);
                    })
                    .catch(err => {
                        showError("Error: " + err.message);
                    });
            });
        })
        .catch(err => {
            showError("Error loading book: " + err.message);
        });
});

function showError(message, isError = true) {
    const errorDiv = document.getElementById("error-message");
    errorDiv.textContent = message;
    errorDiv.style.color = isError ? "#a70000" : "#006600";
    errorDiv.style.backgroundColor = isError ? "#ffdddd" : "#ddffdd";
    errorDiv.style.display = "block";
    setTimeout(() => {
        errorDiv.textContent = "";
        errorDiv.style.display = "none";
    }, 5000);
}
