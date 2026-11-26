package com.bookworm.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "books")
@Getter
@Setter
@NoArgsConstructor
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "title", nullable = false)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id")
    private Author author;

    @Column(name = "publisher", length = 150)
    private String publisher;

    @Column(name = "description")
    private String description;

    @Column(name = "category", nullable = false, length = 100)
    private String category;

    /** Comma separated tags, e.g. "Non-fiction, Self Help". */
    @Column(name = "sub_tags")
    private String subTags;

    @Convert(converter = BookFormatConverter.class)
    @Column(name = "format", length = 50)
    private BookFormat format;

    @Column(name = "language", length = 50)
    private String language = "English";

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "delivery_estimate", length = 100)
    private String deliveryEstimate;

    @Column(name = "rating", precision = 2, scale = 1)
    private BigDecimal rating;

    @Column(name = "copies_sold")
    private Integer copiesSold = 0;

    @Column(name = "cover_image_url")
    private String coverImageUrl;

    @Column(name = "is_recommended")
    private Boolean recommended = Boolean.FALSE;

    @Column(name = "is_bestseller")
    private Boolean bestseller = Boolean.FALSE;

    @Column(name = "is_new_launch")
    private Boolean newLaunch = Boolean.FALSE;
}
