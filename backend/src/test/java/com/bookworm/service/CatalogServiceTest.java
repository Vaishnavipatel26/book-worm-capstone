package com.bookworm.service;

import static com.bookworm.TestData.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.TestData;
import com.bookworm.dto.BookDto.AuthorResponse;
import com.bookworm.dto.BookDto.BookResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.entity.Author;
import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import com.bookworm.repository.AuthorRepository;
import com.bookworm.repository.BookRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

/**
 * The backend has no class called BookService: book browsing, search, detail and related books live in
 * {@link CatalogService}, so that is what this test covers.
 */
@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    @Mock
    private BookRepository books;
    @Mock
    private AuthorRepository authors;

    private CatalogService service;
    private Book book;

    @BeforeEach
    void setUp() {
        service = new CatalogService(books, authors);
        book = TestData.book(10, "The Hound", "250.00", BookFormat.HARDCOVER);
        book.setSubTags("Non-fiction, Self Help , ");
        book.setRating(new BigDecimal("4.5"));
    }

    private Page<Book> pageOf(Book... items) {
        return new PageImpl<>(List.of(items), PageRequest.of(0, 20), items.length);
    }

    private Pageable captureSearchPageable() {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(books).findAll(anySpec(), pageable.capture());
        return pageable.getValue();
    }

    private static Specification<Book> anySpec() {
        return org.mockito.ArgumentMatchers.<Specification<Book>>any();
    }

    // ------------------------------------------------------------------ search

    @Test
    @DisplayName("search: maps books to responses (author ref, format label, trimmed sub tags)")
    void searchMapsBooks() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        PageResponse<BookResponse> result = service.search("hound", null, null, null, null, null, "relevance", 0, 20);

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.content()).hasSize(1);
        BookResponse dto = result.content().get(0);
        assertThat(dto.id()).isEqualTo(10);
        assertThat(dto.title()).isEqualTo("The Hound");
        assertThat(dto.author().name()).isEqualTo("Author 10");
        assertThat(dto.format()).isEqualTo("Hardcover");
        assertThat(dto.subTags()).containsExactly("Non-fiction", "Self Help");
        assertThat(dto.price()).isEqualByComparingTo("250.00");
    }

    @Test
    @DisplayName("search: no matches returns an empty page, not an error")
    void searchWithNoMatches() {
        when(books.findAll(anySpec(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        PageResponse<BookResponse> result = service.search("zzz", null, null, null, null, null, null, 0, 20);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
    }

    @Test
    @DisplayName("search: relevance is the default sort (copies sold, then rating)")
    void searchDefaultSortIsRelevance() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        service.search(null, null, null, null, null, null, null, 0, 20);

        Sort sort = captureSearchPageable().getSort();
        assertThat(sort.getOrderFor("copiesSold").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(sort.getOrderFor("rating").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @DisplayName("search: price_asc and price_desc sort by price")
    void searchSortsByPrice() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        service.search(null, null, null, null, null, null, " PRICE_ASC ", 0, 20);
        service.search(null, null, null, null, null, null, "price_desc", 0, 20);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(books, org.mockito.Mockito.times(2)).findAll(anySpec(), pageable.capture());
        assertThat(pageable.getAllValues().get(0).getSort().getOrderFor("price").getDirection())
                .isEqualTo(Sort.Direction.ASC);
        assertThat(pageable.getAllValues().get(1).getSort().getOrderFor("price").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @DisplayName("search: page and size are clamped to safe values (page >= 0, 1 <= size <= 100)")
    void searchClampsPaging() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        service.search(null, null, null, null, null, null, null, -5, 1000);

        Pageable pageable = captureSearchPageable();
        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(CatalogService.MAX_PAGE_SIZE);
    }

    @Test
    @DisplayName("search: an unknown sort key is rejected with 400 INVALID_SORT")
    void searchRejectsUnknownSort() {
        assertApiError(() -> service.search(null, null, null, null, null, null, "cheapest", 0, 20),
                HttpStatus.BAD_REQUEST, "INVALID_SORT");

        verify(books, never()).findAll(anySpec(), any(Pageable.class));
    }

    @Test
    @DisplayName("search: an unknown format is rejected with 400 INVALID_FORMAT")
    void searchRejectsUnknownFormat() {
        assertApiError(() -> service.search(null, null, "Audiobook", null, null, null, null, 0, 20),
                HttpStatus.BAD_REQUEST, "INVALID_FORMAT");
    }

    @Test
    @DisplayName("search: a lenient format spelling such as 'hard cover' is accepted")
    void searchAcceptsLenientFormat() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        service.search(null, null, "hard cover", null, null, null, null, 0, 20);

        verify(books).findAll(anySpec(), any(Pageable.class));
    }

    @Test
    @DisplayName("search: minPrice greater than maxPrice is rejected with 400 INVALID_PRICE_RANGE")
    void searchRejectsInvertedPriceRange() {
        assertApiError(() -> service.search(null, null, null, null, new BigDecimal("500"), new BigDecimal("100"),
                null, 0, 20), HttpStatus.BAD_REQUEST, "INVALID_PRICE_RANGE");
    }

    // -------------------------------------------------------------------- get

    @Test
    @DisplayName("get: returns the book detail")
    void getBook() {
        when(books.findById(10)).thenReturn(Optional.of(book));

        BookResponse dto = service.get(10);

        assertThat(dto.title()).isEqualTo("The Hound");
        assertThat(dto.rating()).isEqualByComparingTo("4.5");
    }

    @Test
    @DisplayName("get: a book without an author or tags still maps cleanly")
    void getBookWithoutAuthorOrTags() {
        book.setAuthor(null);
        book.setSubTags(null);
        when(books.findById(10)).thenReturn(Optional.of(book));

        BookResponse dto = service.get(10);

        assertThat(dto.author()).isNull();
        assertThat(dto.subTags()).isEmpty();
    }

    @Test
    @DisplayName("get: an unknown book id gives 404")
    void getUnknownBook() {
        when(books.findById(99)).thenReturn(Optional.empty());

        assertApiError(() -> service.get(99), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    // ------------------------------------------------- related / lists / misc

    @Test
    @DisplayName("related: returns related books and caps the limit at 100")
    void relatedBooks() {
        Book other = TestData.book(11, "Rebecca", "199.00", BookFormat.PAPERBACK);
        when(books.findById(10)).thenReturn(Optional.of(book));
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(other));

        List<BookResponse> result = service.related(10, 500);

        assertThat(result).extracting(BookResponse::id).containsExactly(11);
        assertThat(captureSearchPageable().getPageSize()).isEqualTo(CatalogService.MAX_PAGE_SIZE);
    }

    @Test
    @DisplayName("related: an unknown book id gives 404 before any search")
    void relatedForUnknownBook() {
        when(books.findById(99)).thenReturn(Optional.empty());

        assertApiError(() -> service.related(99, 5), HttpStatus.NOT_FOUND, "NOT_FOUND");

        verify(books, never()).findAll(anySpec(), any(Pageable.class));
    }

    @Test
    @DisplayName("bestsellers: sorted by copies sold, highest first")
    void bestsellers() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        PageResponse<BookResponse> result = service.bestsellers(0, 10);

        assertThat(result.content()).hasSize(1);
        assertThat(captureSearchPageable().getSort().getOrderFor("copiesSold").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @DisplayName("newLaunches: newest (highest id) first")
    void newLaunches() {
        when(books.findAll(anySpec(), any(Pageable.class))).thenReturn(pageOf(book));

        service.newLaunches(0, 10);

        assertThat(captureSearchPageable().getSort().getOrderFor("id").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @DisplayName("categories: delegates to the repository")
    void categories() {
        when(books.findDistinctCategories()).thenReturn(List.of("Mystery", "Romance"));

        assertThat(service.categories()).containsExactly("Mystery", "Romance");
    }

    @Test
    @DisplayName("authors: a blank query lists all authors, sorted by name")
    void authorsWithoutQuery() {
        Author author = TestData.author(1, "Agatha Christie");
        author.setBio("Queen of crime");
        when(authors.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(author)));

        PageResponse<AuthorResponse> result = service.authors("   ", 0, 20);

        assertThat(result.content()).extracting(AuthorResponse::name).containsExactly("Agatha Christie");
        assertThat(result.content().get(0).bio()).isEqualTo("Queen of crime");
        verify(authors, never()).findByNameContainingIgnoreCase(anyString(), any(Pageable.class));
    }

    @Test
    @DisplayName("authors: a query is trimmed and searched by name")
    void authorsWithQuery() {
        Author author = TestData.author(1, "Agatha Christie");
        when(authors.findByNameContainingIgnoreCase(eq("agatha"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(author)));

        PageResponse<AuthorResponse> result = service.authors("  agatha ", 0, 20);

        assertThat(result.content()).hasSize(1);
    }
}
