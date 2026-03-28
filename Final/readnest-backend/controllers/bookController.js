import {
  getBooks,
  getBookById,
  getBooksByGenre,
  getBooksByLevel,
  getBooksByGenreAndLevel,
  insertBook,
  updateBook,
  deleteBook
} from '../db/bookQueries.js';

/**
 * handles fetching all books, with optional filters.
 */
export async function getAllBooks(req, res, next) {
  try {
    const { genre, level } = req.query;
    let books;

    if (genre && level) {
      books = await getBooksByGenreAndLevel(genre, level);
    } else if (genre) {
      books = await getBooksByGenre(genre);
    } else if (level) {
      books = await getBooksByLevel(level);
    } else {
      books = await getBooks();
    }

    res.json(books);
  } catch (err) {
    next(err);
  }
}

/**
 * gets a book by ID.
 */
export async function getBook(req, res, next) {
  try {
    const book = await getBookById(parseInt(req.params.id));
    if (!book) return res.status(404).json({ error: 'Book not found' });
    res.json(book);
  } catch (err) {
    next(err);
  }
}

/**
 * creates a new book. it does not add it if title, genre, and level are missing.
 */
export async function createBook(req, res, next) {
  try {
    const { title, genre, level, author_id, cover } = req.body;
    if (!title || !genre || !level || !author_id) {
      return res.status(400).json({ error: 'Missing required book details' });
    }
    const newBook = await insertBook({ title, genre, level, author_id, cover });
    res.status(201).json(newBook);
  } catch (err) {
    next(err);
  }
}

/**
 * updates an existing book.
 */
export async function editBook(req, res, next) {
  try {
    const id = parseInt(req.params.id);
    const { title, genre, level, author_id, cover } = req.body;
    if (!title || !genre || !level) {
      return res.status(400).json({ error: 'Title, genre, and level are required' });
    }
    await updateBook(id, { title, genre, level, author_id, cover });
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}

/**
 * deletes a book.
 */
export async function deleteBookById(req, res, next) {
  try {
    await deleteBook(parseInt(req.params.id));
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}
