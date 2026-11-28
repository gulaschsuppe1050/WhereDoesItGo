package com.wheredoesitgo.orientation.core;

import java.util.ArrayList;
import java.util.List;

/** Outline of the view wedge on the map, as a closed polygon. */
public final class WedgeShape{
    private static final double STEP_DEG = 2; //spacing of the points on the outer arc

    private WedgeShape(){} //only static methods

    public static List<GeoPosition> outline(GeoPosition observer, ViewWedge wedge, double length_m){
        List<GeoPosition> points = new ArrayList<>();
        if(!wedge.all_around) points.add(observer); //tip of the wedge, a full circle has none

        double width = wedge.widthDeg();
        int steps = Math.max(1, (int) Math.ceil(width / STEP_DEG));
        for(int i = 0; i <= steps; i++){
            points.add(observer.destination(wedge.left_deg + width * i / steps, length_m)); //outer arc from left to right
        }
        return points;
    }
}