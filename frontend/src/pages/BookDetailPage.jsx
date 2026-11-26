import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { booksApi, reviewsApi } from '../api'
import BookCover from '../components/BookCover'
import { EmptyState, ErrorMessage, Spinner } from '../components/Feedback'
import StarRating from '../components/StarRating'
import useApi from '../hooks/useApi'
import useAuth from '../hooks/useAuth'
import useBookActions from '../hooks/useBookActions'
import useToast from '../hooks/useToast'
import { MAX_QUANTITY, formatDate, formatPrice, getErrorMessage } from '../utils/format'
import styles from './BookDetailPage.module.css'

function AuthorBio({ author }) {
  // The book payload only carries {id, name}; the bio comes from GET /authors.
  const { data } = useApi(
    () => booksApi.authors(author.name, 100).then((page) => page.content.find((a) => a.id === author.id) ?? null),
    `author-${author.id}`,
  )
  if (!data?.bio) return null
  return (
    <section className={styles.section}>
      <h2>About {data.name}</h2>
      <div className={styles.authorRow}>
        {data.avatarUrl && <img className={styles.avatar} src={data.avatarUrl} alt={data.name} />}
        <p>{data.bio}</p>
      </div>
    </section>
  )
}

function ReviewForm({ bookId, onSubmitted }) {
  const toast = useToast()
  const [rating, setRating] = useState(5)
  const [comment, setComment] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const onSubmit = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      await reviewsApi.submit(bookId, { rating, comment: comment.trim() })
      toast.success('Thanks for your review!')
      setComment('')
      onSubmitted()
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className={styles.reviewForm} onSubmit={onSubmit}>
      <h3>Write a review</h3>
      {error && (
        <p className="alert alert-error" role="alert">
          {error}
        </p>
      )}
      <div className={styles.starPicker} role="radiogroup" aria-label="Rating">
        {[1, 2, 3, 4, 5].map((n) => (
          <button
            key={n}
            type="button"
            role="radio"
            aria-checked={rating === n}
            aria-label={`${n} star${n > 1 ? 's' : ''}`}
            className={n <= rating ? styles.starOn : styles.starOff}
            onClick={() => setRating(n)}
          >
            ★
          </button>
        ))}
      </div>
      <label className="field">
        <span>Your review (optional)</span>
        <textarea rows={4} maxLength={5000} value={comment} onChange={(e) => setComment(e.target.value)} />
      </label>
      <button type="submit" className="btn btn-primary" disabled={busy}>
        {busy ? 'Submitting…' : 'Submit review'}
      </button>
    </form>
  )
}

export default function BookDetailPage() {
  const { id } = useParams()
  const { isRegistered } = useAuth()
  const { addToCart, toggleWishlist, isInWishlist } = useBookActions()
  const [quantity, setQuantity] = useState(1)

  const book = useApi(() => booksApi.get(id), `book-${id}`)
  const reviews = useApi(() => reviewsApi.list(id, { size: 50 }), `reviews-${id}`)

  if (book.loading) return <Spinner label="Loading book…" />
  if (book.error) {
    return <ErrorMessage message={getErrorMessage(book.error)} onRetry={book.reload} />
  }

  const b = book.data
  const wished = isInWishlist(b.id)
  const reviewList = reviews.data?.content ?? []

  return (
    <div>
      <p className={styles.crumbs}>
        <Link to="/">← Back to books</Link>
      </p>
      <div className={styles.layout}>
        <div className={styles.coverCol}>
          <BookCover book={b} />
        </div>
        <div className={styles.info}>
          <h1>{b.title}</h1>
          <p className={styles.by}>by {b.author?.name ?? 'Unknown author'}</p>
          <StarRating value={b.rating} count={reviews.data?.totalElements} />
          <p className={styles.price}>{formatPrice(b.price)}</p>
          <ul className={styles.badges}>
            {b.bestseller && <li>Bestseller</li>}
            {b.newLaunch && <li>New launch</li>}
            {b.recommended && <li>Recommended</li>}
            {b.subTags.map((t) => (
              <li key={t}>{t}</li>
            ))}
          </ul>
          <dl className={styles.facts}>
            <dt>Category</dt>
            <dd>{b.category}</dd>
            {b.format && (
              <>
                <dt>Format</dt>
                <dd>{b.format}</dd>
              </>
            )}
            {b.language && (
              <>
                <dt>Language</dt>
                <dd>{b.language}</dd>
              </>
            )}
            {b.publisher && (
              <>
                <dt>Publisher</dt>
                <dd>{b.publisher}</dd>
              </>
            )}
            {b.deliveryEstimate && (
              <>
                <dt>Availability</dt>
                <dd>{b.deliveryEstimate}</dd>
              </>
            )}
            {b.copiesSold != null && (
              <>
                <dt>Copies sold</dt>
                <dd>{b.copiesSold.toLocaleString('en-IN')}</dd>
              </>
            )}
          </dl>
          <div className={styles.buy}>
            <label className="field field-inline">
              <span>Qty</span>
              <select value={quantity} onChange={(e) => setQuantity(Number(e.target.value))}>
                {Array.from({ length: MAX_QUANTITY }, (_, i) => i + 1).map((n) => (
                  <option key={n} value={n}>
                    {n}
                  </option>
                ))}
              </select>
            </label>
            <button type="button" className="btn btn-primary" onClick={() => addToCart(b, quantity)}>
              Add to Cart
            </button>
            <button type="button" className="btn btn-outline" onClick={() => toggleWishlist(b)}>
              {wished ? '♥ In wishlist' : '♡ Wishlist'}
            </button>
          </div>
        </div>
      </div>

      {b.description && (
        <section className={styles.section}>
          <h2>Description</h2>
          <p className={styles.description}>{b.description}</p>
        </section>
      )}

      {b.author && <AuthorBio author={b.author} />}

      <section className={styles.section}>
        <h2>Customer reviews</h2>
        {reviews.loading && <Spinner label="Loading reviews…" />}
        {reviews.error && <ErrorMessage message={getErrorMessage(reviews.error)} onRetry={reviews.reload} />}
        {!reviews.loading && !reviews.error && reviewList.length === 0 && (
          <EmptyState title="No reviews yet">
            <p>Be the first to review this book.</p>
          </EmptyState>
        )}
        <ul className={styles.reviews}>
          {reviewList.map((r) => (
            <li key={r.id} className={styles.review}>
              <div className={styles.reviewHead}>
                <strong>{r.reviewerName}</strong>
                <StarRating value={r.rating} />
                <time dateTime={r.createdAt}>{formatDate(r.createdAt)}</time>
              </div>
              {r.comment && <p>{r.comment}</p>}
            </li>
          ))}
        </ul>
        {isRegistered ? (
          <ReviewForm bookId={b.id} onSubmitted={reviews.reload} />
        ) : (
          <p className={styles.loginHint}>
            <Link to="/login" state={{ from: `/books/${b.id}` }}>
              Log in
            </Link>{' '}
            to write a review.
          </p>
        )}
      </section>
    </div>
  )
}
