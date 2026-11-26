package com.bookworm.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class BookFormatConverter implements AttributeConverter<BookFormat, String> {

    @Override
    public String convertToDatabaseColumn(BookFormat attribute) {
        return attribute == null ? null : attribute.getLabel();
    }

    @Override
    public BookFormat convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return BookFormat.parse(dbData)
                .orElseThrow(() -> new IllegalStateException("Unknown book format in database"));
    }
}
