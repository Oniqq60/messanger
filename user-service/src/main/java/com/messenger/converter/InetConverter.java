package com.messenger.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.net.InetAddress;
import java.net.UnknownHostException;

@Converter
public class InetConverter implements AttributeConverter<String, InetAddress> {

    @Override
    public InetAddress convertToDatabaseColumn(String attribute) {
        if (attribute == null || attribute.isEmpty()) return null;
        try {
            return InetAddress.getByName(attribute);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Invalid IP address: " + attribute, e);
        }
    }

    @Override
    public String convertToEntityAttribute(InetAddress dbData) {
        return dbData != null ? dbData.getHostAddress() : null;
    }
}