package com.bookworm.controller;

import com.bookworm.dto.BookDto.AuthorResponse;
import com.bookworm.dto.BookDto.BookResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.service.CatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
@Validated
@Tag(name = "Catalog")
@SecurityRequirements
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/books")
    @Operation(summary = "List and search books",
            description = "All filters are optional and combined with AND. sortBy: relevance (default), price_asc, "
                    + "price_desc, rating. format: Paperback, Hardcover or eBook.")
    public PageResponse<BookResponse> search(
            @RequestParam(required = false) @Size(max = 200) String q,
            @RequestParam(required = false) @Size(max = 100) String category,
            @RequestParam(required = false) @Size(max = 50) String format,
            @RequestParam(required = false) @Size(max = 50) String language,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal maxPrice,
            @RequestParam(defaultValue = "relevance") @Size(max = 20) String sortBy,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.search(q, category, format, language, minPrice, maxPrice, sortBy, page, size);
    }

    @GetMapping("/books/recommended")
    public PageResponse<BookResponse> recommended(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.recommended(page, size);
    }

    @GetMapping("/books/bestsellers")
    public PageResponse<BookResponse> bestsellers(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.bestsellers(page, size);
    }

    @GetMapping("/books/new-launches")
    public PageResponse<BookResponse> newLaunches(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.newLaunches(page, size);
    }

    @GetMapping("/books/{bookId}")
    public BookResponse get(@PathVariable int bookId) {
        return catalog.get(bookId);
    }

    @GetMapping("/books/{bookId}/related")
    public List<BookResponse> related(@PathVariable int bookId,
                                      @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return catalog.related(bookId, limit);
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return catalog.categories();
    }

    @GetMapping("/authors")
    public PageResponse<AuthorResponse> authors(@RequestParam(required = false) @Size(max = 200) String q,
                                                @RequestParam(defaultValue = "0") @Min(0) int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.authors(q, page, size);
    }
}
