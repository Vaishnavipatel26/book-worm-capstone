package com.bookworm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogFilteringTest extends AbstractIntegrationTest {

    private List<Integer> ids(String query) throws Exception {
        return getJson("/api/books" + query, null).read("$.content[*].id");
    }

    @Test
    void schemaIsValidAndSeededBooksAreReadable() throws Exception {
        // Context start-up already ran Hibernate schema validation; this proves rows map correctly.
        var book = getJson("/api/books/1", null);
        assertThat(book.<String>read("$.title")).isEqualTo("The Art of Focus");
        assertThat(book.<String>read("$.format")).isEqualTo("Paperback");
        assertThat(book.<String>read("$.author.name")).isEqualTo("Arjun Patel");
        assertThat(book.<List<String>>read("$.subTags")).containsExactly("Non-fiction", "Self Help");
    }

    @Test
    void noFiltersReturnsEverythingMostPopularFirst() throws Exception {
        assertThat(ids("")).containsExactly(2, 4, 1, 3);
    }

    @Test
    void filtersByCategoryIgnoringCase() throws Exception {
        assertThat(ids("?category=romance")).containsExactly(4);
    }

    @Test
    void filtersByFormat() throws Exception {
        assertThat(ids("?format=eBook")).containsExactly(3);
        assertThat(ids("?format=hardcover")).containsExactly(4);
    }

    @Test
    void filtersByLanguage() throws Exception {
        assertThat(ids("?language=Hindi")).containsExactly(4);
    }

    @Test
    void filtersByPriceRange() throws Exception {
        assertThat(ids("?minPrice=300&maxPrice=499&sortBy=price_asc")).containsExactly(1, 4);
    }

    @Test
    void searchMatchesTitleAuthorAndDescription() throws Exception {
        assertThat(ids("?q=adams&sortBy=price_asc")).containsExactly(3, 2);
        assertThat(ids("?q=MIDNIGHT")).containsExactly(2);
        assertThat(ids("?q=heartwarming")).containsExactly(4);
    }

    @Test
    void searchTreatsLikeWildcardsLiterally() throws Exception {
        assertThat(ids("?q=%25")).isEmpty();
    }

    @Test
    void combinesFiltersWithAnd() throws Exception {
        assertThat(ids("?q=adams&format=Paperback")).containsExactly(2);
    }

    @Test
    void sortsByPriceAndRating() throws Exception {
        assertThat(ids("?sortBy=price_asc")).containsExactly(3, 2, 1, 4);
        assertThat(ids("?sortBy=price_desc")).containsExactly(4, 1, 2, 3);
        assertThat(ids("?sortBy=rating")).containsExactly(4, 1, 2, 3);
    }

    @Test
    void paginates() throws Exception {
        var page = getJson("/api/books?size=2&page=1&sortBy=price_asc", null);
        assertThat(page.<List<Integer>>read("$.content[*].id")).containsExactly(1, 4);
        assertThat(page.<Integer>read("$.totalElements")).isEqualTo(4);
        assertThat(page.<Integer>read("$.totalPages")).isEqualTo(2);
    }

    @Test
    void rejectsInvalidParameters() throws Exception {
        mvc.perform(get("/api/books?sortBy=nonsense")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SORT"));
        mvc.perform(get("/api/books?format=vinyl")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/books?minPrice=500&maxPrice=100")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/books?size=1000")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/books?minPrice=-1")).andExpect(status().isBadRequest());
    }

    @Test
    void homePageSectionsUseTheFlags() throws Exception {
        assertThat(getJson("/api/books/recommended", null).<List<Integer>>read("$.content[*].id"))
                .containsExactly(4, 1);
        assertThat(getJson("/api/books/bestsellers", null).<List<Integer>>read("$.content[*].id"))
                .containsExactly(2, 4);
        assertThat(getJson("/api/books/new-launches", null).<List<Integer>>read("$.content[*].id"))
                .containsExactly(3);
    }

    @Test
    void relatedBooksShareAuthorOrCategoryAndExcludeTheBook() throws Exception {
        var related = getJson("/api/books/2/related", null).<List<Integer>>read("$[*].id");
        assertThat(related).containsExactly(3);
    }

    @Test
    void listsCategoriesAndAuthors() throws Exception {
        assertThat(getJson("/api/categories", null).<List<String>>read("$"))
                .containsExactly("Fiction", "Mystery", "Romance", "Self-help");
        assertThat(getJson("/api/authors?q=patel", null).<List<String>>read("$.content[*].name"))
                .containsExactly("Arjun Patel");
    }

    @Test
    void unknownBookIsNotFoundWithGenericError() throws Exception {
        mvc.perform(get("/api/books/9999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Book not found"));
    }
}
