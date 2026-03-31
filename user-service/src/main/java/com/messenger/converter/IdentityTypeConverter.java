package com.messenger.converter;

import com.messenger.entity.User.IdentityType;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class IdentityTypeConverter implements AttributeConverter<IdentityType, String> {

    @Override
    public String convertToDatabaseColumn(IdentityType attribute) {
        return attribute != null ? attribute.name().toLowerCase() : null;
    }

    @Override
    public IdentityType convertToEntityAttribute(String dbData) {
        return dbData != null ? IdentityType.valueOf(dbData.toUpperCase()) : null;
    }
}