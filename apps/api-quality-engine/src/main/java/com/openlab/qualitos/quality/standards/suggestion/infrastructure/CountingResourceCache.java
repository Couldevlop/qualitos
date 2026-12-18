package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.ResourceCache;
import org.apache.pdfbox.pdmodel.documentinterchange.markedcontent.PDPropertyList;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.color.PDColorSpace;
import org.apache.pdfbox.pdmodel.graphics.pattern.PDAbstractPattern;
import org.apache.pdfbox.pdmodel.graphics.shading.PDShading;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Le cache des ressources d'un PDF pendant son extraction, à références FORTES : une
 * ressource chargée le reste jusqu'à la fin de la passe. Le cache par défaut de PDFBox
 * ne garde que des références faibles ; une police libérée y serait décodée de nouveau.
 *
 * <p>Une police indirecte (référencée par la page) est chargée là, et une seule fois :
 * quand PDFBox ne l'y trouve pas, il va la décoder, et ses flux sont débités du budget
 * à ce moment. Un dépassement interrompt alors le chargement.
 */
final class CountingResourceCache implements ResourceCache {

    /** Ce que coûte le chargement d'une police. */
    @FunctionalInterface
    interface FontCharge {
        void charge(COSDictionary font) throws IOException;
    }

    private final FontCharge fontCharge;
    private final Map<COSObject, PDFont> fonts = new HashMap<>();
    private final Map<COSObject, PDColorSpace> colorSpaces = new HashMap<>();
    private final Map<COSObject, PDExtendedGraphicsState> extGStates = new HashMap<>();
    private final Map<COSObject, PDShading> shadings = new HashMap<>();
    private final Map<COSObject, PDAbstractPattern> patterns = new HashMap<>();
    private final Map<COSObject, PDPropertyList> properties = new HashMap<>();
    private final Map<COSObject, PDXObject> xobjects = new HashMap<>();

    CountingResourceCache(FontCharge fontCharge) {
        this.fontCharge = fontCharge;
    }

    @Override
    public PDFont getFont(COSObject indirect) {
        PDFont font = fonts.get(indirect);
        if (font == null && indirect.getObject() instanceof COSDictionary dictionary) {
            try {
                fontCharge.charge(dictionary);
            } catch (IOException exceeded) {
                throw new UncheckedIOException(exceeded);
            }
        }
        return font;
    }

    @Override
    public void put(COSObject indirect, PDFont font) {
        fonts.put(indirect, font);
    }

    @Override
    public PDColorSpace getColorSpace(COSObject indirect) {
        return colorSpaces.get(indirect);
    }

    @Override
    public void put(COSObject indirect, PDColorSpace colorSpace) {
        colorSpaces.put(indirect, colorSpace);
    }

    @Override
    public PDExtendedGraphicsState getExtGState(COSObject indirect) {
        return extGStates.get(indirect);
    }

    @Override
    public void put(COSObject indirect, PDExtendedGraphicsState extGState) {
        extGStates.put(indirect, extGState);
    }

    @Override
    public PDShading getShading(COSObject indirect) {
        return shadings.get(indirect);
    }

    @Override
    public void put(COSObject indirect, PDShading shading) {
        shadings.put(indirect, shading);
    }

    @Override
    public PDAbstractPattern getPattern(COSObject indirect) {
        return patterns.get(indirect);
    }

    @Override
    public void put(COSObject indirect, PDAbstractPattern pattern) {
        patterns.put(indirect, pattern);
    }

    @Override
    public PDPropertyList getProperties(COSObject indirect) {
        return properties.get(indirect);
    }

    @Override
    public void put(COSObject indirect, PDPropertyList propertyList) {
        properties.put(indirect, propertyList);
    }

    @Override
    public PDXObject getXObject(COSObject indirect) {
        return xobjects.get(indirect);
    }

    @Override
    public void put(COSObject indirect, PDXObject xobject) {
        xobjects.put(indirect, xobject);
    }
}
