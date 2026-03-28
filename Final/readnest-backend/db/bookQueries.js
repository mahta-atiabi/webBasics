import db from './database.js';

/**
 * gets all books from the database.
 */
export function getBooks() {
  return db.prepare("SELECT * FROM books").all();
}

/**
 * gets a book by its ID.
 */
export function getBookById(id) {
  return db.prepare(`
    SELECT
      books.*,
      authors.name AS author_name,
      authors.nationality,
      authors.description AS author_description
    FROM books
    LEFT JOIN authors ON books.author_id = authors.id
    WHERE books.id = ?
  `).get(id);
}


/**
 * returns books by genre.
 */
export function getBooksByGenre(genre) {
  return db.prepare("SELECT * FROM books WHERE genre = ?").all(genre);
}

/**
 * returns books by level.
 */
export function getBooksByLevel(level) {
  return db.prepare("SELECT * FROM books WHERE level = ?").all(level);
}

/**
 * returns books by genre and level.
 */
export function getBooksByGenreAndLevel(genre, level) {
  return db.prepare("SELECT * FROM books WHERE genre = ? AND level = ?").all(genre, level);
}

/**
 * inserts a new book.
 */
export function insertBook({ title, genre, level, author_id, cover }) {
  if (!title || !genre || !level) {
    throw new Error("Title, genre, and level are required to insert a book.");
  }

  const stmt = db.prepare(`
    INSERT INTO books (title, genre, level, author_id, cover)
    VALUES (?, ?, ?, ?, ?)
  `);
  const result = stmt.run(title, genre, level, author_id, cover);
  return getBookById(result.lastInsertRowid);
}

/**
 * updates a book's information.
 */
export function updateBook(id, { title, genre, level, author_id, cover }) {
  if (!title || !genre || !level) {
    throw new Error("Title, genre, and level are required to update a book.");
  }

  db.prepare(`
    UPDATE books
    SET title = ?, genre = ?, level = ?, author_id = ?, cover = ?
    WHERE id = ?
  `).run(title, genre, level, author_id, cover, id);
}

/**
 * deletes a book by ID.
 */
export function deleteBook(id) {
  return db.prepare("DELETE FROM books WHERE id = ?").run(id);
}
