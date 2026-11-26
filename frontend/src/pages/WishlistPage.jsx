import { Link } from 'react-router-dom'
import BookCover from '../components/BookCover'
import { EmptyState } from '../components/Feedback'
import StarRating from '../components/StarRating'
import useAuth from '../hooks/useAuth'
import useStore from '../hooks/useStore'
import useToast from '../hooks/useToast'
import { formatPrice, getErrorMessage } from '../utils/format'
import styles from './WishlistPage.module.css'

export default function WishlistPage() {
  const { ensureSession } = useAuth()
  const { wishlistItems, addToCart, removeFromWishlist } = useStore()
  const toast = useToast()

  const moveToCart = async (book) => {
    try {
      await ensureSession()
      await addToCart(book.id, 1)
      await removeFromWishlist(book.id)
      toast.success(`"${book.title}" moved to cart`)
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  const remove = async (book) => {
    try {
      await removeFromWishlist(book.id)
      toast.info('Removed from wishlist')
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  if (wishlistItems.length === 0) {
    return (
      <EmptyState title="Your wishlist is empty">
        <p>
          Save books you love and they will show up here. <Link to="/">Browse books</Link>
        </p>
      </EmptyState>
    )
  }

  return (
    <div>
      <h1>Wishlist</h1>
      <ul className={styles.list}>
        {wishlistItems.map(({ id, book }) => (
          <li key={id} className={styles.row}>
            <Link to={`/books/${book.id}`} className={styles.cover}>
              <BookCover book={book} />
            </Link>
            <div className={styles.info}>
              <h3>
                <Link to={`/books/${book.id}`}>{book.title}</Link>
              </h3>
              <p className={styles.author}>{book.author?.name}</p>
              <StarRating value={book.rating} />
              <p className={styles.price}>{formatPrice(book.price)}</p>
            </div>
            <div className={styles.actions}>
              <button type="button" className="btn btn-primary" onClick={() => moveToCart(book)}>
                Move to Cart
              </button>
              <button type="button" className="btn btn-outline" onClick={() => remove(book)}>
                Remove
              </button>
            </div>
          </li>
        ))}
      </ul>
    </div>
  )
}
