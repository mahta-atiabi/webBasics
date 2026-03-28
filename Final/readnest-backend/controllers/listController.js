import {
  getAllLists,
  getListById,
  getBooksInList,
  insertList,
  updateList,
  deleteList,
  addBookToList,
  removeBookFromList,
  renameList
} from '../db/listQueries.js';

/**
 * gets all reading lists.
 * @param {import('express').request} req - express request object.
 * @param {import('express').response} res - express response object.
 * @param {function} next - express next middleware function.
 */
export async function getLists(req, res, next) {
  try {
    const lists = await getAllLists();
    res.json(lists);
  } catch (err) {
    next(err);
  }
}

/**
 * gets a specific reading list by ID including the books that are in it..
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {Function} next
 */
export async function getList(req, res, next) {
  try {
    const id = parseInt(req.params.id);
    const list = await getListById(id);
    if (!list) return res.status(404).json({ error: 'List not found' });

    const books = await getBooksInList(id);
    res.json({ ...list, books });
  } catch (err) {
    next(err);
  }
}

/**
 * creates a new reading list.
 * @param {import('express').request} req
 * @param {import('express').response} res
 * @param {Function} next
 */
export async function createList(req, res, next) {
  try {
    const { name } = req.body;
    if (!name) return res.status(400).json({ error: 'List name is required' });
    const newList = await insertList(name);
    res.status(201).json(newList);
  } catch (err) {
    next(err);
  }
}

/**
 * renames an existing reading list.
 * @param {import('express').request} req
 * @param {import('express').response} res
 * @param {Function} next
 */
export async function editList(req, res, next) {
  try {
    const id = parseInt(req.params.id);
    const { name } = req.body;
    if (!name) return res.status(400).json({ error: 'List name is required' });
    await updateList(id, name);
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}

/**
 * deletes a reading list by its ID.
 * @param {import('express').request} req
 * @param {import('express').response} res
 * @param {Function} next
 */
export async function deleteListById(req, res, next) {
  try {
    await deleteList(parseInt(req.params.id));
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}

/**
 * adds a book to a specific reading list.
 * @param {import('express').request} req
 * @param {import('express').response} res
 * @param {Function} next
 */
export async function addBookToListHandler(req, res, next) {
  try {
    const listId = parseInt(req.params.listId);
    const bookId = parseInt(req.params.bookId);

    if (!listId || !bookId) {
      return res.status(400).json({ error: "Missing list or book ID." });
    }

    const result = await addBookToList(listId, bookId);
    res.status(201).json({ message: "Book added to list", result });
  } catch (err) {
    next(err);
  }
}

/**
 * removes a book from a specific readinglist.
 * @param {import('express').Request} req
 * @param {import('express').Response} res
 * @param {Function} next
 */
export async function removeBook(req, res, next) {
  try {
    const listId = parseInt(req.params.listId);
    const bookId = parseInt(req.params.bookId);
    await removeBookFromList(listId, bookId);
    res.status(204).send();
  } catch (err) {
    next(err);
  }
}
