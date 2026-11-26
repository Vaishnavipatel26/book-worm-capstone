-- Test data. Ids are fixed so tests can refer to them.
INSERT INTO authors (id, name, bio) VALUES
    (1, 'Arjun Patel', 'Writes about focus.'),
    (2, 'James Adams', 'Writes thrillers.');

INSERT INTO books (id, title, author_id, publisher, description, category, sub_tags, format, language, price,
                   rating, copies_sold, is_recommended, is_bestseller, is_new_launch) VALUES
    (1, 'The Art of Focus', 1, 'Pub A', 'Practical guide to mastering focus', 'Self-help',
        'Non-fiction, Self Help', 'Paperback', 'English', 399.00, 4.5, 500, TRUE, FALSE, FALSE),
    (2, 'The Midnight Hour', 2, 'Pub B', 'Haunting tale of a forgotten past', 'Fiction',
        'Fiction, Thriller, Horror', 'Paperback', 'English', 299.00, 4.2, 900, FALSE, TRUE, FALSE),
    (3, 'The Vanishing House', 2, 'Pub B', 'A chilling mystery', 'Mystery',
        'Fiction, Horror', 'eBook', 'English', 99.00, 4.0, 100, FALSE, FALSE, TRUE),
    (4, 'Beneath the Stars', NULL, 'Pub C', 'A heartwarming romance', 'Romance',
        'Fiction, Love, Drama', 'Hardcover', 'Hindi', 499.00, 4.8, 700, TRUE, TRUE, FALSE);

SELECT setval('authors_id_seq', 100);
SELECT setval('books_id_seq', 100);
