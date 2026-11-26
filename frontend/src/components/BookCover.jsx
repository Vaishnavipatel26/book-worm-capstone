import { useState } from 'react'
import styles from './BookCover.module.css'

/** Cover image with a text placeholder when the URL is missing or fails to load. */
export default function BookCover({ book, className = '' }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const url = book.coverImageUrl
  const showImage = url && failedUrl !== url
  return (
    <div className={`${styles.cover} ${className}`}>
      {showImage ? (
        <img src={url} alt={`Cover of ${book.title}`} loading="lazy" onError={() => setFailedUrl(url)} />
      ) : (
        <span className={styles.placeholder}>{book.title}</span>
      )}
    </div>
  )
}
