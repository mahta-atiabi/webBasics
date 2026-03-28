import express from 'express';
import {
  getLists,
  getList,
  createList,
  editList,
  deleteListById,
  addBookToListHandler,
  removeBook
} from '../controllers/listController.js';

const router = express.Router();

router.get('/', getLists);
router.get('/:id', getList);
router.post('/', createList);
router.put('/:id', editList); // rename list
router.delete('/:id', deleteListById);
router.post('/:listId/books/:bookId', addBookToListHandler);
router.delete('/:listId/books/:bookId', removeBook);

export default router;
