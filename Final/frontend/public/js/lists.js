document.addEventListener("DOMContentLoaded", () => {
    const container = document.getElementById("listContainer");
    const addInput = document.getElementById("listName");
    const addButton = document.querySelector("form#createListForm button");

    function renderLists(lists) {
        container.innerHTML = '';
        lists.forEach(list => {
            const item = document.createElement("div");
            item.className = "list-item";

            const link = document.createElement("a");
            link.href = `listDetails.html?id=${list.id}`;
            link.textContent = list.name;
            link.className = "list-link";

            const deleteBtn = document.createElement("button");
            deleteBtn.innerHTML = "🗑️";
            deleteBtn.className = "delete-btn";
            deleteBtn.title = `Delete "${list.name}"`;

            deleteBtn.addEventListener("click", () => {
                if (confirm(`Are you sure you want to delete "${list.name}"?`)) {
                    fetch(`http://localhost:3000/lists/${list.id}`, { method: 'DELETE' })
                        .then(() => loadLists())
                        .catch(err => console.error("Failed to delete list:", err));
                }
            });

            item.appendChild(link);
            item.appendChild(deleteBtn);
            container.appendChild(item);
        });
    }

    function loadLists() {
        fetch('http://localhost:3000/lists')
            .then(res => res.json())
            .then(data => renderLists(data))
            .catch(err => console.error("Failed to load lists:", err));
    }

    addButton.addEventListener("click", (e) => {
        e.preventDefault();
        const name = addInput.value.trim();
        if (name) {
            fetch('http://localhost:3000/lists', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ name })
            })
                .then(res => res.json())
                .then(() => {
                    addInput.value = '';
                    loadLists();
                })
                .catch(err => console.error("Failed to add list:", err));
        }
    });

    loadLists();
});
