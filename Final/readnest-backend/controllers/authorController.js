
import {
  getAuthors,
  getAuthorById,
  insertAuthor,
  updateAuthor,
  deleteAuthor
} from '../db/authorQueries.js';

/**
 * gets a list of all authors.
 */
export async function getAllAuthors(req, res, next) {
  try {
    const authors = await getAuthors();
    res.json(authors);
  } catch (err) {
    next(err);
  }
}

/**
 * gets one author by their ID.
 */
export async function getAuthor(req, res, next) {
  try {
    const id = parseInt(req.params.id);
    const author = await getAuthorById(id);
    if (!author) return res.status(404).json({ error: 'Author not found' });
    res.json(author);
  } catch (err) {
    next(err);
  }
}

/**
 * adds a new author to the system.
 */
export async function createAuthor(req, res, next) {
  try {
    const { name, bio } = req.body;
    if (!name) {
      return res.status(400).json({ error: 'Author name is required' });
    }
    const newAuthor = await insertAuthor({ name, bio });
    res.status(201).json(newAuthor);
  } catch (err) {
    next(err);
  }
}

/**
 * edits details of an existing author.
 */
export async function editAuthor(req, res, next) {
  try {
    const id = parseInt(req.params.id);
    const { name, bio } = req.body;
    if (!name) {
      return res.status(400).json({ error: 'Author name is required' });
    }
    await updateAuthor(id, { name, bio });
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}

/**
 * removes an author by ID.
 */
export async function deleteAuthorById(req, res, next) {
  try {
    const id = parseInt(req.params.id);
    await deleteAuthor(id);
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}
