
document.addEventListener("DOMContentLoaded", () => {
    const params = new URLSearchParams(window.location.search);
    const listId = params.get("id");

    const listTitle = document.getElementById("listTitle");
    const listBooks = document.getElementById("listBooks");
    const renameInput = document.getElementById("renameInput");
    const renameButton = document.getElementById("renameButton");
    const loadingMsg = document.getElementById("loadingMessage");

    if (!listId) {
        showError("List ID is missing in URL.");
        return;
    }

    function loadList() {
        fetch(`http://localhost:3000/lists/${listId}`)
            .then(res => {
                if (!res.ok) throw new Error("Failed to fetch list");
                return res.json();
            })
            .then(data => {
                loadingMsg.remove();

                if (!data.name || !data.books) {
                    throw new Error("Invalid data structure from server");
                }

                listTitle.textContent = data.name;
                renameInput.value = data.name;
                listBooks.innerHTML = "";

                if (data.books.length === 0) {
                    const emptyMsg = document.createElement("p");
                    emptyMsg.textContent = "This list has no books yet.";
                    listBooks.appendChild(emptyMsg);
                    return;
                }

                data.books.forEach(book => {
                    const item = document.createElement("div");
                    item.className = "book-item";

                    const cover = document.createElement("img");
                    cover.src = `http://localhost:3000/${book.cover || "covers/default.jpg"}`;
                    cover.alt = `${book.title} cover`;
                    cover.className = "book-cover";
                    cover.addEventListener("click", () => {
                        window.location.href = `bookDetails.html?id=${book.id}`;
                    });

                    const info = document.createElement("div");
                    info.innerHTML = `
                        <h3 class="book-title">${book.title}</h3>
                        <p><strong>Genre:</strong> ${book.genre}</p>
                        <p><strong>Level:</strong> ${book.level}</p>
                    `;
                    info.style.cursor = "pointer";
                    info.addEventListener("click", () => {
                        window.location.href = `bookDetails.html?id=${book.id}`;
                    });

                    const removeBtn = document.createElement("button");
                    removeBtn.textContent = "Remove";
                    removeBtn.className = "remove-button";
                    removeBtn.addEventListener("click", () => {
                        fetch(`http://localhost:3000/lists/${listId}/books/${book.id}`, {
                            method: "DELETE"
                        })
                            .then(res => {
                                if (!res.ok) throw new Error("Failed to remove book");
                                loadList();
                            })
                            .catch(err => showError("Error removing book: " + err.message));
                    });

                    item.appendChild(cover);
                    item.appendChild(info);
                    item.appendChild(removeBtn);
                    listBooks.appendChild(item);
                });
            })
            .catch(err => {
                showError("Error loading list: " + err.message);
            });
    }

    renameButton.addEventListener("click", () => {
        const newName = renameInput.value.trim();
        if (!newName) {
            showError("List name cannot be empty.");
            return;
        }

        fetch(`http://localhost:3000/lists/${listId}`, {
            method: "PUT",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name: newName })
        })
            .then(res => {
                if (!res.ok) throw new Error("Failed to rename list");
                loadList();
            })
            .catch(err => showError("Error renaming list: " + err.message));
    });

    function showError(message) {
        const errorDiv = document.getElementById("error-message");
        errorDiv.textContent = message;
        errorDiv.style.display = "block";
        setTimeout(() => {
            errorDiv.textContent = "";
            errorDiv.style.display = "none";
        }, 5000);
    }

    loadList();
});
