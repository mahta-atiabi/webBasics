import express from 'express';
import cors from 'cors';
import path from 'path';
import { fileURLToPath } from 'url';
import { errorHandler } from './middleware/errorHandler.js';


import bookRoutes from './routes/books.js';
import listRoutes from './routes/lists.js';
import authorRoutes from './routes/authors.js';
import bookListRoutes from './routes/bookLists.js';

import './db/database.js';

const app = express();
const port = 3000;


const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// Middleware
app.use(cors());
app.use(express.json());


app.use(express.static(path.join(__dirname, '../frontend/public')));

app.get('/hello/:name', (req, res) => {
  res.send('Hello, ' + req.params.name);
});


app.use('/books', bookRoutes);
app.use('/lists', listRoutes);
app.use('/authors', authorRoutes);
app.use('/lists', bookListRoutes);

/*Error handler */
app.use(errorHandler);


/* Start server */
app.listen(port, () => {
  console.log(`Server is running on port ${port}`);
});
