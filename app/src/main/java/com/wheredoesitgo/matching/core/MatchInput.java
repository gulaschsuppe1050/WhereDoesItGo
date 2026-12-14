package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.orientation.core.CameraFov;
import com.wheredoesitgo.orientation.core.DeviceOrientation;
import com.wheredoesitgo.orientation.core.GeoPosition;
import com.wheredoesitgo.orientation.core.ViewWedge;

import java.util.Collections;
import java.util.List;

/** Everything the matcher needs for one moment. */
public final class MatchInput{
    public final long time_s;                       //unix seconds of the frame
    public final GeoPosition observer;              //own position
    public final double observer_alt_m;             //own altitude
    public final DeviceOrientation orientation;     //where the phone points to
    public final CameraFov fov;                     //field of view of the analyzed frame
    public final ViewWedge wedge;                   //azimuth range of the image
    public final int frame_width;                   //size of the analyzed frame in pixels
    public final int frame_height;
    public final List<DetectedContrail> contrails;  //contrails in this frame
    public final List<FlightTrack> flights;         //aircraft in the air around the observer

    public MatchInput(long time_s, GeoPosition observer, double observer_alt_m, DeviceOrientation orientation, CameraFov fov, ViewWedge wedge, int frame_width, int frame_height, List<DetectedContrail> contrails, List<FlightTrack> flights){
        this.time_s = time_s;
        this.observer = observer;
        this.observer_alt_m = observer_alt_m;
        this.orientation = orientation;
        this.fov = fov;
        this.wedge = wedge;
        this.frame_width = frame_width;
        this.frame_height = frame_height;
        this.contrails = Collections.unmodifiableList(contrails);
        this.flights = Collections.unmodifiableList(flights);
    }
}