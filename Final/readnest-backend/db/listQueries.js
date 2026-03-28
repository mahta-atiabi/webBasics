import db from './database.js';

/**
 * Gets all reading lists.
 */
export function getAllLists() {
  return db.prepare("SELECT * FROM lists").all();
}

/**
 * Fetch a list by its ID.
 */
export function getListById(id) {
  return db.prepare("SELECT * FROM lists WHERE id = ?").get(id);
}

/**
 * Fetch all books from a list.
 */
export function getBooksInList(listId) {
  return db.prepare(`
    SELECT b.* FROM books b
    JOIN book_list bl ON b.id = bl.book_id
    WHERE bl.list_id = ?
  `).all(listId);
}

/**
 * Create a new list.
 */
export function insertList(name) {
  if (!name) throw new Error("List name is required.");
  const stmt = db.prepare("INSERT INTO lists (name) VALUES (?)");
  const result = stmt.run(name);
  return getListById(result.lastInsertRowid);
}

/**
 * updates a list name.
 */
export function updateList(id, name) {
  if (!name) throw new Error("List name is required to update.");
  db.prepare("UPDATE lists SET name = ? WHERE id = ?").run(name, id);
}

/**
 * deletes a list.
 */
export function deleteList(id) {
  db.prepare("DELETE FROM lists WHERE id = ?").run(id);
}

/**
 * adds a book to a list.
 */
export function addBookToList(listId, bookId) {
  db.prepare("INSERT OR IGNORE INTO book_list (list_id, book_id) VALUES (?, ?)").run(listId, bookId);
}

/**
 * removes a book from a list.
 */
export function removeBookFromList(listId, bookId) {
  return db.prepare("DELETE FROM book_list WHERE list_id = ? AND book_id = ?").run(listId, bookId);
}

/**
 * renames a list.
 */
export function renameList(id, newName) {
  return db.prepare("UPDATE lists SET name = ? WHERE id = ?").run(newName, id);
}
