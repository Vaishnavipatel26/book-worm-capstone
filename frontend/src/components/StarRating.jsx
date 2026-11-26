import styles from './StarRating.module.css'

/** Read-only star display for a 0-5 rating (rating may be null for unrated books). */
export default function StarRating({ value, count }) {
  const rating = Number(value ?? 0)
  const percent = Math.max(0, Math.min(100, (rating / 5) * 100))
  return (
    <span className={styles.wrap} title={value == null ? 'No rating yet' : `${rating.toFixed(1)} out of 5`}>
      <span className={styles.stars} aria-hidden="true">
        <span className={styles.empty}>★★★★★</span>
        <span className={styles.filled} style={{ width: `${percent}%` }}>
          ★★★★★
        </span>
      </span>
      <span className={styles.label}>
        {value == null ? 'No ratings' : rating.toFixed(1)}
        {count != null ? ` (${count})` : ''}
      </span>
    </span>
  )
}
