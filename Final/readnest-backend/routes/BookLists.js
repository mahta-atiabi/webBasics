import express from 'express';
import { addBookToListHandler } from '../controllers/listController.js';





const router = express.Router();

router.post('/:listId/books/:bookId', addBookToListHandler);


export default router;
