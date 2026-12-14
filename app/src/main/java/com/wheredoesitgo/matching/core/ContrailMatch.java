package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.flights.core.FlightState;

import java.util.Collections;
import java.util.List;

/** Result for one contrail: the flight that fits best, or none. */
public final class ContrailMatch{
    public final DetectedContrail contrail;
    public final FlightState flight; //null if no flight fits
    public final double score;       //your own measure, e.g. 0 = bad .. 1 = perfect
    public final String note;        //short explanation for the debug display
    public final List<CandidateScore> candidates; //every flight that was scored for this contrail, unsorted, empty if none
    public ContrailMatch(DetectedContrail contrail, FlightState flight, double score, String note){
        this(contrail, flight, score, note, Collections.emptyList());
    }

    public ContrailMatch(DetectedContrail contrail, FlightState flight, double score, String note, List<CandidateScore> candidates){
        this.contrail = contrail;
        this.flight = flight;
        this.score = score;
        this.note = note;
        this.candidates = Collections.unmodifiableList(candidates);
    }
}