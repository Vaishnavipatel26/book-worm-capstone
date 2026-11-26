import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { booksApi } from '../api'
import BookCard from '../components/BookCard'
import { EmptyState, ErrorMessage, Spinner } from '../components/Feedback'
import useApi from '../hooks/useApi'
import { SORT_OPTIONS, getErrorMessage } from '../utils/format'
import styles from './HomePage.module.css'

const PAGE_SIZE = 12

export default function HomePage() {
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const category = params.get('category') ?? ''
  const sortBy = params.get('sortBy') ?? 'relevance'
  const page = Math.max(0, Number(params.get('page')) || 0)

  const [draft, setDraft] = useState(q)

  const update = (changes) => {
    const next = new URLSearchParams(params)
    Object.entries(changes).forEach(([k, v]) => {
      if (v === '' || v == null || v === 0) next.delete(k)
      else next.set(k, String(v))
    })
    setParams(next)
  }

  const categories = useApi(() => booksApi.categories(), 'categories')
  const books = useApi(
    () => booksApi.search({ q, category, sortBy, page, size: PAGE_SIZE }),
    `${q}|${category}|${sortBy}|${page}`,
  )

  const onSearch = (e) => {
    e.preventDefault()
    update({ q: draft.trim(), page: 0 })
  }

  const result = books.data

  return (
    <div>
      <section className={styles.hero}>
        <h1>Find your next favourite book</h1>
        <form className={styles.search} onSubmit={onSearch} role="search">
          <input
            type="search"
            value={draft}
            maxLength={200}
            onChange={(e) => setDraft(e.target.value)}
            placeholder="Search by title, author or keyword"
            aria-label="Search books"
          />
          <button type="submit" className="btn btn-primary">
            Search
          </button>
        </form>
      </section>

      <section className={styles.filters} aria-label="Filters">
        <label className="field field-inline">
          <span>Genre</span>
          <select value={category} onChange={(e) => update({ category: e.target.value, page: 0 })}>
            <option value="">All genres</option>
            {(categories.data ?? []).map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </label>
        <label className="field field-inline">
          <span>Sort by</span>
          <select value={sortBy} onChange={(e) => update({ sortBy: e.target.value === 'relevance' ? '' : e.target.value, page: 0 })}>
            {SORT_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </label>
        {(q || category) && (
          <button
            type="button"
            className="btn btn-outline"
            onClick={() => {
              setDraft('')
              setParams(new URLSearchParams())
            }}
          >
            Clear filters
          </button>
        )}
        {result && <span className={styles.count}>{result.totalElements} books</span>}
      </section>

      {books.loading && <Spinner label="Loading books…" />}
      {books.error && <ErrorMessage message={getErrorMessage(books.error)} onRetry={books.reload} />}
      {!books.loading && result && result.content.length === 0 && (
        <EmptyState title="No books found">
          <p>Try a different search or genre.</p>
        </EmptyState>
      )}

      {!books.loading && result && result.content.length > 0 && (
        <>
          <div className="grid-books">
            {result.content.map((book) => (
              <BookCard key={book.id} book={book} />
            ))}
          </div>
          {result.totalPages > 1 && (
            <nav className={styles.pager} aria-label="Pagination">
              <button type="button" className="btn btn-outline" disabled={page === 0} onClick={() => update({ page: page - 1 })}>
                ← Previous
              </button>
              <span>
                Page {result.page + 1} of {result.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-outline"
                disabled={page + 1 >= result.totalPages}
                onClick={() => update({ page: page + 1 })}
              >
                Next →
              </button>
            </nav>
          )}
        </>
      )}
    </div>
  )
}
