import { Link } from 'react-router-dom'
import useBookActions from '../hooks/useBookActions'
import { formatPrice } from '../utils/format'
import BookCover from './BookCover'
import StarRating from './StarRating'
import styles from './BookCard.module.css'

export default function BookCard({ book }) {
  const { addToCart, toggleWishlist, isInWishlist } = useBookActions()
  const wished = isInWishlist(book.id)

  return (
    <article className={styles.card}>
      <Link to={`/books/${book.id}`} className={styles.coverLink}>
        <BookCover book={book} />
      </Link>
      <button
        type="button"
        className={`${styles.heart} ${wished ? styles.hearted : ''}`}
        onClick={() => toggleWishlist(book)}
        aria-pressed={wished}
        aria-label={wished ? 'Remove from wishlist' : 'Add to wishlist'}
      >
        {wished ? '♥' : '♡'}
      </button>
      <div className={styles.body}>
        <h3 className={styles.title}>
          <Link to={`/books/${book.id}`}>{book.title}</Link>
        </h3>
        <p className={styles.author}>{book.author?.name ?? 'Unknown author'}</p>
        <StarRating value={book.rating} />
        <p className={styles.price}>{formatPrice(book.price)}</p>
        <div className={styles.actions}>
          <button type="button" className="btn btn-primary" onClick={() => addToCart(book)}>
            Add to Cart
          </button>
          <button type="button" className="btn btn-outline" onClick={() => toggleWishlist(book)}>
            {wished ? 'Wishlisted' : 'Wishlist'}
          </button>
        </div>
      </div>
    </article>
  )
}
