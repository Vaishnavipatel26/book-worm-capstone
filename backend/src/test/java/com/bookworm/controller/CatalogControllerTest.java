package com.bookworm.controller;

import static com.bookworm.controller.ControllerTestSupport.mvc;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.TestData;
import com.bookworm.dto.BookDto.BookResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import com.bookworm.exception.ApiException;
import com.bookworm.service.CatalogService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;

/** Book browsing is served by CatalogController / CatalogService (there is no BookService class). */
@ExtendWith(MockitoExtension.class)
class CatalogControllerTest {

    @Mock
    private CatalogService catalog;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvc(new CatalogController(catalog));
    }

    private static BookResponse bookDto() {
        Book book = TestData.book(10, "The Hound", "250.00", BookFormat.HARDCOVER);
        book.setRating(new BigDecimal("4.5"));
        return BookResponse.from(book);
    }

    @Test
    @DisplayName("GET /api/books: passes filters to the service and returns the page")
    void searchBooks() throws Exception {
        when(catalog.search("hound", "Mystery", "Hardcover", null, new BigDecimal("100"), new BigDecimal("500"),
                "price_asc", 1, 5))
                .thenReturn(new PageResponse<>(List.of(bookDto()), 1, 5, 6, 2));

        mvc.perform(get("/api/books").param("q", "hound").param("category", "Mystery")
                        .param("format", "Hardcover").param("minPrice", "100").param("maxPrice", "500")
                        .param("sortBy", "price_asc").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("The Hound"))
                .andExpect(jsonPath("$.content[0].author.name").value("Author 10"))
                .andExpect(jsonPath("$.content[0].format").value("Hardcover"))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    @DisplayName("GET /api/books: defaults are relevance, page 0, size 20")
    void searchUsesDefaults() throws Exception {
        when(catalog.search(null, null, null, null, null, null, "relevance", 0, 20))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    @DisplayName("GET /api/books: an invalid sort key surfaces as 400 INVALID_SORT")
    void searchInvalidSort() throws Exception {
        when(catalog.search(null, null, null, null, null, null, "cheapest", 0, 20))
                .thenThrow(ApiException.badRequest("INVALID_SORT", "bad sort"));

        mvc.perform(get("/api/books").param("sortBy", "cheapest"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SORT"));
    }

    @Test
    @DisplayName("GET /api/books/{id}: returns the book detail")
    void getBook() throws Exception {
        when(catalog.get(10)).thenReturn(bookDto());

        mvc.perform(get("/api/books/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.price").value(250.00))
                .andExpect(jsonPath("$.rating").value(4.5));
    }

    @Test
    @DisplayName("GET /api/books/{id}: an unknown book gives 404 with a generic body")
    void getUnknownBook() throws Exception {
        when(catalog.get(99)).thenThrow(ApiException.notFound("Book not found"));

        mvc.perform(get("/api/books/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Book not found"));
    }

    @Test
    @DisplayName("GET /api/books/{id}: a non-numeric id gives a generic 400 (not a stack trace)")
    void getBookWithBadId() throws Exception {
        mvc.perform(get("/api/books/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("HTTP_400"));

        verifyNoInteractions(catalog);
    }

    @Test
    @DisplayName("GET /api/categories: returns the category names")
    void categories() throws Exception {
        when(catalog.categories()).thenReturn(List.of("Mystery", "Romance"));

        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("Mystery"))
                .andExpect(jsonPath("$.length()").value(2));
    }
}
