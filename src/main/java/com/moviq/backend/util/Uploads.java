/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.util;

import com.moviq.backend.exception.ApiException;
import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;

/** Uploaded documents (invoices, receipts, proofs of delivery): PDF, PNG or JPEG up to 5 MB, checked by their first bytes. */
public final class Uploads {

    public static final long MAX_FILE = 5L * 1024 * 1024;

    private Uploads() {
    }

    /** The file's bytes, refused when empty, too large or not really a PDF, PNG or JPEG (whatever its name says). */
    public static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Choose a file");
        }
        if (file.getSize() > MAX_FILE) {
            throw ApiException.badRequest("The file is larger than 5 MB");
        }
        try {
            byte[] b = file.getBytes();
            if (kindOf(b) == null) {
                throw ApiException.badRequest("Upload a PDF, PNG or JPEG file");
            }
            return b;
        } catch (IOException e) {
            throw ApiException.badRequest("The file could not be read");
        }
    }

    /** The content type from the file's first bytes. */
    public static String contentType(byte[] bytes) {
        String k = kindOf(bytes);
        return k != null ? k : "application/octet-stream";
    }

    /** PDF, PNG or JPEG from the first bytes, or null. */
    public static String kindOf(byte[] b) {
        if (b.length > 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') {
            return "application/pdf";
        }
        if (b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length > 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        return null;
    }

    /** The file name without folders or odd characters, at most 200 characters. */
    public static String safeName(String name) {
        String n = name == null || name.isBlank() ? "document" : name.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._ -]", "_");
        n = n.isBlank() ? "document" : n;
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }
}
