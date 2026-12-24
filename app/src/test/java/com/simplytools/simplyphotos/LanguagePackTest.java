/*
 * Copyright (c) 2026 by the SimplyPhoto authors.
 *
 * This file is part of SimplyPhoto.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.simplytools.simplyphotos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Checks the translations against the English texts. Missing translations are allowed (Android shows
 * the English text), but not texts that the app no longer has or that crash when they are formatted.
 */
public class LanguagePackTest {
    private static final File RES = new File("src/main/res");
    private static final String[] TEXT_FILES = {"strings.xml", "html-pages.xml"};
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");

    @Test
    public void translationsHaveNoTextsThatTheAppDoesNotKnow() throws Exception {
        final Map<String, String> english = readTexts(new File(RES, "values"));
        final List<String> unknown = new ArrayList<>();
        for (File language : languages()) {
            for (String name : readTexts(language).keySet()) {
                if (!english.containsKey(name)) unknown.add(language.getName() + "/" + name);
            }
        }
        assertEquals(Collections.emptyList(), unknown);
    }

    @Test
    public void translationsHaveTheSamePlaceholdersAsEnglish() throws Exception {
        final Map<String, String> english = readTexts(new File(RES, "values"));
        final List<String> different = new ArrayList<>();
        for (File language : languages()) {
            for (Map.Entry<String, String> text : readTexts(language).entrySet()) {
                final String original = english.get(text.getKey());
                if (original != null && !placeholders(original).equals(placeholders(text.getValue()))) {
                    different.add(language.getName() + "/" + text.getKey());
                }
            }
        }
        assertEquals(Collections.emptyList(), different);
    }

    private static List<File> languages() {
        final List<File> result = new ArrayList<>();
        final File[] folders = RES.listFiles();
        if (folders != null) {
            for (File folder : folders) {
                if (folder.getName().startsWith("values-") && new File(folder, "strings.xml").exists()) {
                    result.add(folder);
                }
            }
        }
        assertTrue("translations found in " + RES.getAbsolutePath(), result.size() > 1);
        return result;
    }

    private static Map<String, String> readTexts(File folder) throws Exception {
        final DocumentBuilder parser = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        final Map<String, String> result = new TreeMap<>();
        for (String fileName : TEXT_FILES) {
            final File file = new File(folder, fileName);
            if (!file.exists()) continue;
            final NodeList texts = parser.parse(file).getElementsByTagName("string");
            for (int i = 0; i < texts.getLength(); i++) {
                final Element text = (Element) texts.item(i);
                result.put(text.getAttribute("name"), text.getTextContent());
            }
        }
        return result;
    }

    private static List<String> placeholders(String text) {
        final List<String> result = new ArrayList<>();
        final Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) result.add(matcher.group());
        Collections.sort(result);
        return result;
    }
}
