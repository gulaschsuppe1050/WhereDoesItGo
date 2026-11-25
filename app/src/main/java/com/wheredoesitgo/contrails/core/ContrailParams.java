package com.wheredoesitgo.contrails.core;

/**
 * Settings of the detector. Most sizes are a part of the image width, so they do not depend
 * on the video resolution. Values that rarely change are constants in {@link ContrailDetector}.
 */
public class ContrailParams{

    //size of the analyzed image
    /** Each frame is scaled down to this width in pixels. */
    public int workWidth = 640;

    //contrast map
    /**
     * Window size of the median background, as part of the image width.
     * Has to be a lot wider than the widest contrail, otherwise the contrail disappears.
     */
    public double backgroundWindowFraction = 0.25;
    /** How much brighter than its surroundings a pixel has to be to belong to a contrail. */
    public double minContrast = 30;

    //shape of a contrail
    /**
     * Maximum width of a contrail, as part of the image width. Used for three things:
     * - sky mask: narrower gaps in the sky count as sky (this is the contrail itself)
     * - wider areas (clouds) are removed before searching for lines
     * - lines that are closer together than this are the same contrail
     */
    public double maxStreakWidthFraction = 0.06;
    /** Minimum length of a contrail, as part of the image width. */
    public double minLengthFraction = 0.05;
    /** Biggest allowed gap inside a contrail, as part of the image width. */
    public double maxGapFraction = 0.10;

    //sky mask
    /** Minimum brightness of a sky pixel (V in HSV). */
    public int skyMinValue = 60;
    /** Maximum texture (median of the edge strength). Buildings and trees have a lot, sky does not. */
    public double skyMaxTexture = 20;
}
