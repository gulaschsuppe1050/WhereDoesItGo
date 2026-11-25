package com.wheredoesitgo;

import com.wheredoesitgo.contrails.core.LineSegment;
import org.opencv.core.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Result of one analyzed frame. Immutable, so it can be handed to the UI thread. */
public final class ContrailResult{
    public final List<LineSegment> contrails; //center lines in frame coordinates
    public final List<Point> fronts;          //front end per contrail, same order, entries can be null
    public final int frame_width;             //size of the analyzed (upright) frame
    public final int frame_height;
    public final long processing_ms;          //time for conversion + detection

    public ContrailResult(List<LineSegment> contrails, List<Point> fronts, int frame_width, int frame_height, long processing_ms){
        this.contrails = Collections.unmodifiableList(new ArrayList<>(contrails)); //copy, the detector reuses its own lists
        this.fronts = Collections.unmodifiableList(new ArrayList<>(fronts));
        this.frame_width = frame_width;
        this.frame_height = frame_height;
        this.processing_ms = processing_ms;
    }
}
