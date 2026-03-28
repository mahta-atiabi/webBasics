import express from 'express';
import {
  getAllAuthors,
  getAuthor,
  createAuthor,
  deleteAuthorById
} from '../controllers/authorController.js';




const router = express.Router();

router.get('/', getAllAuthors);
router.get('/:id', getAuthor);
router.post('/', createAuthor);
router.delete('/:id', deleteAuthorById);


export default router;
