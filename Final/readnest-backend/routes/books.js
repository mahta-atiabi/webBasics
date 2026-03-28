import express from 'express';
import {
  getAllBooks,
  getBook,
  createBook,
  editBook,
  deleteBookById
} from '../controllers/bookController.js';

const router = express.Router();

router.get('/', getAllBooks);
router.get('/:id', getBook);
router.post('/', createBook);
router.put('/:id', editBook);
router.delete('/:id', deleteBookById);

export default router;
