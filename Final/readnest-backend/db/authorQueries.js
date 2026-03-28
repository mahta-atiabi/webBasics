import db from './database.js';

/**
 * gets all authors from the database.
 * @returns {Array} All author records.
 */
export function getAuthors() {
  return db.prepare('SELECT * FROM author').all();
}

/**
 * finds a specific author by ID.
 * @param {number} id - The author ID.
 * @returns {Object|null} The author or null.
 */
export function getAuthorById(id) {
  return db.prepare('SELECT * FROM author WHERE author_id = ?').get(id);
}

/**
 * inserts a new author.
 * @param {Object} author - Author details.
 * @param {string} author.name - Author's name (required).
 * @param {string} [author.bio] - Author's biography (optional).
 * @returns {Object} The inserted author.
 */
export function insertAuthor({ name, bio }) {
  if (!name) throw new Error("Author name is required");

  const stmt = db.prepare(`
    INSERT INTO author (name, bio)
    VALUES (?, ?)
  `);
  const result = stmt.run(name, bio);
  return getAuthorById(result.lastInsertRowid);
}

/**
 * updates an existing author by ID.
 * @param {number} id - ID of the author.
 * @param {Object} author - Updated details.
 */
export function updateAuthor(id, { name, bio }) {
  if (!name) throw new Error("Author name is required for update");

  db.prepare(`
    UPDATE author SET name = ?, bio = ? WHERE author_id = ?
  `).run(name, bio, id);
}

/**
 * deletes an author from the database.
 * @param {number} id - ID of the author to delete.
 */
export function deleteAuthor(id) {
  db.prepare('DELETE FROM author WHERE author_id = ?').run(id);
}
