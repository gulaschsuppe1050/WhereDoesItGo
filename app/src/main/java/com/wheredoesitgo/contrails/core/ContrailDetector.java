package com.wheredoesitgo.contrails.core;

import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Point;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds contrails in a video frame. A contrail is a long straight line that is
 * a bit brighter than the sky next to it.
 *
 * Steps:
 * 1. shrink the frame and convert it to gray
 * 2. contrast map (gray minus median background), only inside the sky
 * 3. find lines
 * 4. keep only lines that show up in enough frames (see StreakTracker)
 * 5. area of each contrail
 *
 * This class only returns results, drawing is up to the caller.
 * It only needs org.opencv.core and imgproc, so it also runs on Android.
 */
public class ContrailDetector{

    //fixed values that rarely need to change
    /** Hue range of blue sky (OpenCV hue goes from 0 to 180). */
    private static final int SKY_HUE_MIN = 85, SKY_HUE_MAX = 135;
    /** Bright pixels up to this saturation count as white or gray (cloud, contrail). */
    private static final int SKY_MAX_SAT_GRAY = 50;
    /** Sky regions smaller than this part of the image are dropped. */
    private static final double SKY_MIN_AREA_FRACTION = 0.02;
    /** Distance to the border of the sky in pixels, so roofs and the horizon do not disturb. */
    private static final int SKY_ERODE_PX = 10;
    /** Minimum Hough votes of a line, relative to the minimum length. */
    private static final double HOUGH_VOTE_FACTOR = 0.5;
    /** Lines with a smaller angle difference (and close to each other) are the same contrail. */
    private static final double NMS_ANGLE_DEG = 10;
    /** Part of the length that must really contain contrail pixels, the rest can be gaps. */
    private static final double MIN_SUPPORT = 0.5;
    /** Search range across the line in pixels, because the Hough line is not exactly centered. */
    private static final int PERP_SEARCH_PX = 3;
    /** Maximum number of different lines to check per frame. */
    private static final int MAX_LINES = 60;
    /** Shape check: minimum part of regular sample points. */
    private static final double MIN_REGULARITY = 0.7;
    /** Distance between sample points along the line in pixels. */
    private static final double REGULARITY_STEP_PX = 2;
    /** Minimum brightness change along the line (relative to the mean) to tell front from back. */
    private static final double FRONT_MIN_DROP = 0.1;

    /** A possible contrail line and the result of its shape check. */
    public static final class Candidate{
        public final LineSegment line;   //in working resolution
        public final double regularity;  //0 to 1
        public final boolean accepted;

        Candidate(LineSegment line, double regularity, boolean accepted){
            this.line = line;
            this.regularity = regularity;
            this.accepted = accepted;
        }
    }

    private final List<Candidate> candidates = new ArrayList<>();

    private final ContrailParams p;

    //reused buffers
    private final Mat small = new Mat();
    private final Mat gray = new Mat();
    private final Mat half = new Mat();
    private final Mat bgQ = new Mat();
    private final Mat background = new Mat();
    private final Mat contrast = new Mat();
    private final Mat skyMask = new Mat();
    private final Mat notSky = new Mat();
    private final Mat tmpA = new Mat();
    private final Mat tmpB = new Mat();
    private final Mat gradX = new Mat();
    private final Mat gradY = new Mat();
    private final Mat labels = new Mat();
    private final Mat stats = new Mat();
    private final Mat centroids = new Mat();
    //the sky mask is computed at a quarter of the working resolution
    private static final int SKY_SCALE = 4;
    private final Mat smallQ = new Mat();
    private final Mat hsvQ = new Mat();
    private final Mat gradQ = new Mat();
    private final Mat skyQ = new Mat();
    private final Mat kernel3 = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(3, 3));

    private final Mat streakMask = new Mat();
    private final Mat houghLines = new Mat();
    private final Mat kernel5 = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(5, 5));

    private final List<LineSegment> lastContrails = new ArrayList<>();
    /** Lines found in the current frame (working resolution), not stabilized yet. */
    private final List<LineSegment> rawLines = new ArrayList<>();
    /** Direction to the front {ux, uy, weight} for each entry of rawLines. */
    private final List<double[]> rawFrontVotes = new ArrayList<>();
    /** Front point of each shown contrail in frame coordinates, null if not known yet. */
    private final List<Point> lastFronts = new ArrayList<>();
    private final StreakTracker tracker = new StreakTracker();
    /** Area of the shown contrails (working resolution, 255 = contrail). */
    private final Mat areaMask = new Mat();

    public ContrailDetector(){
        this(new ContrailParams());
    }

    public ContrailDetector(ContrailParams params){
        this.p = params;
    }

    public ContrailParams getParams(){ return p; }

    /** Call this when a new video starts. */
    public void reset(){
        lastContrails.clear();
        rawLines.clear();
        rawFrontVotes.clear();
        lastFronts.clear();
        candidates.clear();
        tracker.reset();
    }

    /** Center lines of the detected contrails, in coordinates of the last frame. */
    public List<LineSegment> getLastContrails(){ return Collections.unmodifiableList(lastContrails); }

    /**
     * Front end (where the plane is) of each contrail, same order as {@link #getLastContrails()}.
     * In frame coordinates, null as long as the direction is not clear.
     */
    public List<Point> getLastFronts(){ return Collections.unmodifiableList(lastFronts); }

    /** Analyzes a BGR frame. The frame is not changed. */
    public void process(Mat frame){
        //1. shrink and convert to gray
        double scale = Math.min(1.0, (double) p.workWidth / frame.cols());
        Imgproc.resize(frame, small,
                new Size(Math.round(frame.cols() * scale), Math.round(frame.rows() * scale)),
                0, 0, Imgproc.INTER_AREA);
        Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY);

        //2. contrast map and sky mask
        computeContrast();
        computeSkyMask();
        Core.bitwise_not(skyMask, notSky);
        contrast.setTo(new Scalar(0), notSky);

        //3. lines of this frame
        findLines();

        //4. only keep lines that were found in several frames
        int w = contrast.cols();
        tracker.update(rawLines, rawFrontVotes, p.maxStreakWidthFraction * w, p.maxGapFraction * w);
        List<StreakTracker.Track> stableTracks = tracker.visible();
        List<LineSegment> stable = new ArrayList<>();
        for(StreakTracker.Track t : stableTracks) stable.add(t.line);

        //5. area of the shown contrails
        computeArea(stable);

        lastContrails.clear();
        lastFronts.clear();
        for(StreakTracker.Track t : stableTracks){
            lastContrails.add(t.line.scaled(1.0 / scale));
            double[] f = t.front();
            lastFronts.add(f == null ? null : new Point(f[0] / scale, f[1] / scale));
        }
    }

    /**
     * Finds the lines of the current frame.
     * a) contrail pixels: contrast above minContrast
     * b) remove areas that are wider than a contrail (clouds)
     * c) Hough transform with infinite lines, so gaps only cost some votes
     * d) merge lines that are almost the same, so a wide contrail gives one line
     * e) find start and end along each line, gaps up to maxGap are allowed
     * f) shape check: only keep bands with straight edges
     */
    private void findLines(){
        rawLines.clear();
        rawFrontVotes.clear();
        candidates.clear();
        int w = contrast.cols(), h = contrast.rows();
        double maxWidthPx = p.maxStreakWidthFraction * w;
        double minLen = p.minLengthFraction * w;
        double maxGap = p.maxGapFraction * w;

        //a) threshold
        Imgproc.threshold(contrast, streakMask, p.minContrast, 255, Imgproc.THRESH_BINARY);

        //b) the opening removes everything narrow, only wide areas (clouds) are left
        //   and these get subtracted. Half resolution to save time.
        Imgproc.resize(streakMask, half, new Size(w / 2.0, h / 2.0), 0, 0, Imgproc.INTER_NEAREST);
        int k = Math.max(3, (int) Math.round(maxWidthPx / 2.0) + 1) | 1;
        Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(k, k));
        Imgproc.morphologyEx(half, half, Imgproc.MORPH_OPEN, kernel);
        kernel.release();
        Imgproc.resize(half, tmpA, streakMask.size(), 0, 0, Imgproc.INTER_NEAREST);
        Core.subtract(streakMask, tmpA, streakMask);

        //c) Hough
        int votes = (int) Math.max(10, minLen * HOUGH_VOTE_FACTOR);
        Imgproc.HoughLines(streakMask, houghLines, 1, Math.PI / 180, votes);

        //d) and e)
        byte[] m = new byte[w * h];
        streakMask.get(0, 0, m);
        byte[] lum = new byte[w * h];
        gray.get(0, 0, lum);
        byte[] con = new byte[w * h];
        contrast.get(0, 0, con);
        List<double[]> kept = new ArrayList<>();
        for(int i=0;i<houghLines.rows() && kept.size()<MAX_LINES;i++){
            double[] rt = houghLines.get(i, 0); //sorted by votes, strongest first
            if(isDuplicate(rt[0], rt[1], kept, maxWidthPx)) continue;
            kept.add(rt);
            LineSegment seg = extent(rt[0], rt[1], m, lum, w, h, minLen, maxGap, maxWidthPx);
            if(seg != null){
                //f) clean band (contrail) or frayed (cloud)?
                double[] band = regularity(seg, m, w, h, maxWidthPx / 2 + PERP_SEARCH_PX);
                double reg = band[0];
                if(!Double.isNaN(band[1])){
                    //move the line to the measured center of the band,
                    //the Hough line is often a bit tilted in wide bands
                    double len = seg.length();
                    double nx = -(seg.y2 - seg.y1) / len, ny = (seg.x2 - seg.x1) / len;
                    seg = new LineSegment(seg.x1 + nx * band[1], seg.y1 + ny * band[1],
                            seg.x2 + nx * band[2], seg.y2 + ny * band[2]);
                    //measure the shape again with the corrected line
                    reg = regularity(seg, m, w, h, maxWidthPx / 2 + PERP_SEARCH_PX)[0];
                }
                boolean ok = reg >= MIN_REGULARITY;
                candidates.add(new Candidate(seg, reg, ok));
                if(ok){
                    rawLines.add(seg);
                    rawFrontVotes.add(frontVote(seg, con, w, h));
                }
                //use up these pixels, so there is no second line on the same contrail or cloud
                clearCorridor(m, w, h, seg, maxWidthPx / 2 + PERP_SEARCH_PX);
            }
        }
    }

    /**
     * Measures how regular the band along the line is (0 to 1).
     *
     * At each sample point the left and right edge of the band are measured across the line.
     * Both edges of a contrail are straight lines, even if it gets wider. Clouds have frayed edges.
     * A sample point is regular if
     * - both edges are close to their fitted line and
     * - the band does not reach the limit of the maximum contrail width.
     * Gaps are skipped.
     *
     * @return {part of regular points, offset of the band center at the start, offset at the end},
     *         the offsets are NaN if there are not enough sample points
     */
    private static double[] regularity(LineSegment s, byte[] m, int w, int h, double radius){
        double len = s.length();
        double dx = (s.x2 - s.x1) / len, dy = (s.y2 - s.y1) / len;
        double nx = -dy, ny = dx;
        int r = (int) Math.ceil(radius);
        int n = Math.max(1, (int) (len / REGULARITY_STEP_PX));
        double[] ts = new double[n + 1], lefts = new double[n + 1], rights = new double[n + 1];
        boolean[] clipped = new boolean[n + 1];
        int count = 0;

        for(int i=0;i<=n;i++){
            double t = i * len / n;
            double x = s.x1 + dx * t, y = s.y1 + dy * t;
            //pixels across the line
            boolean[] on = new boolean[2 * r + 1];
            for(int o=-r;o<=r;o++){
                int xi = (int) Math.round(x + nx * o), yi = (int) Math.round(y + ny * o);
                on[o + r] = xi >= 0 && yi >= 0 && xi < w && yi < h && m[yi * w + xi] != 0;
            }
            //start at the band pixel closest to the line
            int seed = Integer.MIN_VALUE;
            for(int d=0;d<=PERP_SEARCH_PX && seed==Integer.MIN_VALUE;d++){
                if(on[r + d]) seed = d;
                else if(on[r - d]) seed = -d;
            }
            if(seed == Integer.MIN_VALUE) continue; //gap
            int left = seed, right = seed;
            while(left - 1 >= -r && on[left - 1 + r]) left--;
            while(right + 1 <= r && on[right + 1 + r]) right++;
            ts[count] = t;
            lefts[count] = left;
            rights[count] = right;
            clipped[count] = left == -r || right == r;
            count++;
        }
        if(count < 5) return new double[]{0, Double.NaN, Double.NaN};

        double[] widths = new double[count];
        for(int i=0;i<count;i++) widths[i] = rights[i] - lefts[i] + 1;
        java.util.Arrays.sort(widths);
        double medW = widths[count / 2];
        double tol = 0.01 * medW + 2.5; //allowed distance: 1% of the width + 2.5px

        double[] fitL = lineFit(ts, lefts, count), fitR = lineFit(ts, rights, count);
        int regular = 0;
        for(int i=0;i<count;i++){
            double dl = Math.abs(lefts[i] - (fitL[0] + fitL[1] * ts[i]));
            double dr = Math.abs(rights[i] - (fitR[0] + fitR[1] * ts[i]));
            if(dl <= tol && dr <= tol && !clipped[i]) regular++;
        }
        //the center of the band is the mean of both edge lines, at the start and at the end
        double c0 = (fitL[0] + fitR[0]) / 2;
        double c1 = (fitL[0] + fitL[1] * len + fitR[0] + fitR[1] * len) / 2;
        return new double[]{(double) regular / count, c0, c1};
    }

    /** Linear regression y = a + b * x over the first n values, returns {a, b}. */
    private static double[] lineFit(double[] x, double[] y, int n){
        double mx = 0, my = 0;
        for(int i=0;i<n;i++){ mx += x[i]; my += y[i]; }
        mx /= n;
        my /= n;
        double sxx = 0, sxy = 0;
        for(int i=0;i<n;i++){
            sxx += (x[i] - mx) * (x[i] - mx);
            sxy += (x[i] - mx) * (y[i] - my);
        }
        double b = sxx > 1e-9 ? sxy / sxx : 0;
        return new double[]{my - b * mx, b};
    }

    /**
     * Tells front from back. A contrail normally gets darker from the front (plane) to the back,
     * so the brighter end is the front.
     *
     * @return {ux, uy, weight}: unit vector from back to front and how clear it is (0 to 1),
     *         weight 0 means there is no clear change in brightness
     */
    private static double[] frontVote(LineSegment s, byte[] con, int w, int h){
        double len = s.length();
        double dx = (s.x2 - s.x1) / len, dy = (s.y2 - s.y1) / len;
        int n = Math.max(1, (int) (len / REGULARITY_STEP_PX));
        double[] ts = new double[n + 1], ks = new double[n + 1];
        int count = 0;
        double sum = 0;
        for(int i=0;i<=n;i++){
            double t = i * len / n;
            int k = 0; //brightest value across the line
            for(int o=-PERP_SEARCH_PX;o<=PERP_SEARCH_PX;o++){
                k = Math.max(k, Math.max(0, sample(con, w, h, s.x1 + dx * t - dy * o, s.y1 + dy * t + dx * o)));
            }
            if(k == 0) continue; //gap
            ts[count] = t;
            ks[count] = k;
            sum += k;
            count++;
        }
        if(count < 5) return new double[]{0, 0, 0};
        double slope = lineFit(ts, ks, count)[1];
        double drop = Math.abs(slope) * len / (sum / count); //brightness change relative to the mean
        double weight = drop < FRONT_MIN_DROP ? 0 : Math.min(1, drop);
        double sign = slope > 0 ? 1 : -1; //positive slope: end 2 is brighter, so it is the front
        return new double[]{sign * dx, sign * dy, weight};
    }

    /** Sets all mask pixels around the line to 0. */
    private static void clearCorridor(byte[] m, int w, int h, LineSegment s, double radius){
        double len = s.length();
        double dx = (s.x2 - s.x1) / len, dy = (s.y2 - s.y1) / len;
        int r = (int) Math.ceil(radius);
        //steps of half a pixel, full steps would miss some pixels on tilted lines
        for(double t=-r;t<=len+r;t+=0.5){
            for(double o=-r;o<=r;o+=0.5){
                int xi = (int) Math.round(s.x1 + dx * t - dy * o);
                int yi = (int) Math.round(s.y1 + dy * t + dx * o);
                if(xi >= 0 && yi >= 0 && xi < w && yi < h) m[yi * w + xi] = 0;
            }
        }
    }

    /** Value of the image at (x, y) or -1 outside of the image. */
    private static int sample(byte[] img, int w, int h, double x, double y){
        int xi = (int) Math.round(x), yi = (int) Math.round(y);
        if(xi < 0 || yi < 0 || xi >= w || yi >= h) return -1;
        return img[yi * w + xi] & 0xFF;
    }

    /** Checks if the line is almost the same as one we already have. */
    private static boolean isDuplicate(double rho, double theta, List<double[]> kept, double maxDist){
        double maxAngle = Math.toRadians(NMS_ANGLE_DEG);
        for(double[] k : kept){
            double dTheta = Math.abs(theta - k[1]);
            double dRho = Math.abs(rho - k[0]);
            if(dTheta > Math.PI / 2){ //(rho, theta) is the same line as (-rho, theta - pi)
                dTheta = Math.PI - dTheta;
                dRho = Math.abs(rho + k[0]);
            }
            if(dTheta <= maxAngle && dRho <= maxDist) return true;
        }
        return false;
    }

    /**
     * Walks along the line through the image and finds the longest part with contrail pixels.
     * Gaps up to maxGap are allowed.
     *
     * A point only counts if it is darker on both sides of the line. At the edge of a cloud
     * one side is the bright cloud itself, so it does not count.
     *
     * @return the segment or null if it is too short or has too many gaps
     */
    private LineSegment extent(double rho, double theta, byte[] m, byte[] lum, int w, int h,
                               double minLen, double maxGap, double sideOffset){
        double nx = Math.cos(theta), ny = Math.sin(theta); //normal
        double x0 = rho * nx, y0 = rho * ny;               //closest point to the origin
        double dx = -ny, dy = nx;                          //direction
        int reach = (int) Math.ceil(Math.hypot(w, h));

        int bestStart = 0, bestEnd = -1, bestSupport = 0;
        boolean active = false;
        int start = 0, last = 0, support = 0;
        for(int t=-reach;t<=reach+1;t++){
            boolean on = false;
            if(t <= reach){
                double x = x0 + dx * t, y = y0 + dy * t;
                int center = -1; //brightest contrail pixel across the line
                for(int o=-PERP_SEARCH_PX;o<=PERP_SEARCH_PX;o++){
                    int xi = (int) Math.round(x + nx * o), yi = (int) Math.round(y + ny * o);
                    if(xi >= 0 && yi >= 0 && xi < w && yi < h && m[yi * w + xi] != 0){
                        center = Math.max(center, lum[yi * w + xi] & 0xFF);
                    }
                }
                if(center >= 0){
                    int left = sample(lum, w, h, x - nx * sideOffset, y - ny * sideOffset);
                    int right = sample(lum, w, h, x + nx * sideOffset, y + ny * sideOffset);
                    double need = p.minContrast / 2;
                    boolean okL = left < 0 || center - left >= need;
                    boolean okR = right < 0 || center - right >= need;
                    on = okL && okR && (left >= 0 || right >= 0);
                }
            }
            if(on){
                if(!active){ active = true; start = t; support = 0; }
                support++;
                last = t;
            } else if(active && (t - last > maxGap || t > reach)){
                if(last - start > bestEnd - bestStart){
                    bestStart = start; bestEnd = last; bestSupport = support;
                }
                active = false;
            }
        }
        double len = bestEnd - bestStart;
        if(len < minLen || bestSupport < MIN_SUPPORT * len) return null;
        return new LineSegment(x0 + dx * bestStart, y0 + dy * bestStart,
                x0 + dx * bestEnd, y0 + dy * bestEnd);
    }

    /** Contrast = gray minus median background. Everything darker than its surroundings becomes 0. */
    private void computeContrast(){
        //The median runs at a quarter of the resolution to save time.
        //The window has to be a lot wider than the contrail, otherwise
        //the contrail itself becomes the background.
        Imgproc.resize(gray, bgQ, new Size(gray.cols() / 4.0, gray.rows() / 4.0),
                0, 0, Imgproc.INTER_AREA);
        int k = Math.max(3, (int) Math.round(p.backgroundWindowFraction * bgQ.cols())) | 1;
        Imgproc.medianBlur(bgQ, bgQ, k);
        Imgproc.resize(bgQ, background, gray.size(), 0, 0, Imgproc.INTER_LINEAR);
        Core.subtract(gray, background, contrast); //negative values become 0
    }

    /**
     * A pixel is sky if it has the color of the sky and not much texture. Only big regions count.
     * This runs at a quarter of the working resolution, because the median was very slow before.
     * All pixel sizes are scaled to that resolution.
     */
    private void computeSkyMask(){
        Size q = new Size(Math.round(small.cols() / (double) SKY_SCALE),
                Math.round(small.rows() / (double) SKY_SCALE));

        //color: blue or bright white/gray
        Imgproc.resize(small, smallQ, q, 0, 0, Imgproc.INTER_AREA);
        Imgproc.cvtColor(smallQ, hsvQ, Imgproc.COLOR_BGR2HSV);
        Core.inRange(hsvQ, new Scalar(SKY_HUE_MIN, 0, p.skyMinValue),
                new Scalar(SKY_HUE_MAX, 255, 255), tmpA);
        Core.inRange(hsvQ, new Scalar(0, 0, p.skyMinValue),
                new Scalar(180, SKY_MAX_SAT_GRAY, 255), tmpB);
        Core.bitwise_or(tmpA, tmpB, skyQ);

        //Texture: median of the edge strength around the pixel. A single contrail only covers
        //a small part of the window and hardly changes the median, buildings and trees do.
        //The edges are computed at working resolution to keep fine texture, then scaled down.
        Imgproc.Sobel(gray, gradX, CvType.CV_16S, 1, 0);
        Imgproc.Sobel(gray, gradY, CvType.CV_16S, 0, 1);
        Core.convertScaleAbs(gradX, tmpA);
        Core.convertScaleAbs(gradY, tmpB);
        Core.addWeighted(tmpA, 0.5, tmpB, 0.5, 0, tmpA);
        Imgproc.resize(tmpA, gradQ, q, 0, 0, Imgproc.INTER_AREA);
        Imgproc.medianBlur(gradQ, gradQ, 5); //about 20 pixels in working resolution
        Imgproc.threshold(gradQ, gradQ, p.skyMaxTexture, 255, Imgproc.THRESH_BINARY_INV);
        Core.bitwise_and(skyQ, gradQ, skyQ);

        //close small holes and remove small spots
        Imgproc.morphologyEx(skyQ, skyQ, Imgproc.MORPH_CLOSE, kernel3);
        Imgproc.morphologyEx(skyQ, skyQ, Imgproc.MORPH_OPEN, kernel3);

        //Bring contrails back into the sky: a contrail is narrow and has sky on both sides.
        //Closing with a big kernel fills these narrow gaps, big areas like buildings stay out.
        int kc = Math.max(3, (int) Math.round(p.maxStreakWidthFraction * skyQ.cols())) | 1;
        Mat bigKernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(kc, kc));
        Imgproc.morphologyEx(skyQ, skyQ, Imgproc.MORPH_CLOSE, bigKernel);
        bigKernel.release();

        removeSmallRegions(skyQ, SKY_MIN_AREA_FRACTION * skyQ.total());

        int erodeQ = (int) Math.round(SKY_ERODE_PX / (double) SKY_SCALE);
        if(erodeQ > 0){
            Mat k = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, new Size(2 * erodeQ + 1, 2 * erodeQ + 1));
            Imgproc.erode(skyQ, skyQ, k);
            k.release();
        }

        //back to working resolution, linear and threshold for smooth edges
        Imgproc.resize(skyQ, skyMask, small.size(), 0, 0, Imgproc.INTER_LINEAR);
        Imgproc.threshold(skyMask, skyMask, 127, 255, Imgproc.THRESH_BINARY);
    }

    private void removeSmallRegions(Mat mask, double minArea){
        int n = Imgproc.connectedComponentsWithStats(mask, labels, stats, centroids, 8, CvType.CV_32S);
        boolean[] keep = new boolean[n];
        for(int i=1;i<n;i++){
            keep[i] = stats.get(i, Imgproc.CC_STAT_AREA)[0] >= minArea;
        }
        int[] lab = new int[(int) labels.total()];
        labels.get(0, 0, lab);
        byte[] out = new byte[lab.length];
        for(int i=0;i<lab.length;i++) out[i] = keep[lab[i]] ? (byte) 255 : 0;
        mask.put(0, 0, out);
    }

    /**
     * Area of the contrails: all pixels close to a shown line with at least half of minContrast.
     * We already know where the contrail is, so a lower threshold is fine here.
     */
    private void computeArea(List<LineSegment> lines){
        areaMask.create(contrast.size(), CvType.CV_8UC1);
        areaMask.setTo(new Scalar(0));
        if(lines.isEmpty()) return;
        int corridor = (int) Math.round(p.maxStreakWidthFraction * contrast.cols()) + 2 * PERP_SEARCH_PX;
        for(LineSegment l : lines){
            Imgproc.line(areaMask, new Point(l.x1, l.y1), new Point(l.x2, l.y2), new Scalar(255), corridor);
        }
        Imgproc.threshold(contrast, tmpB, p.minContrast / 2, 255, Imgproc.THRESH_BINARY);
        Core.bitwise_and(areaMask, tmpB, areaMask);
        Imgproc.morphologyEx(areaMask, areaMask, Imgproc.MORPH_CLOSE, kernel5);
    }

    /** Contrast map of the last frame (working resolution, only sky). Do not change it. */
    public Mat getContrast(){ return contrast; }

    /** Sky mask of the last frame (working resolution, 255 = sky). Do not change it. */
    public Mat getSkyMask(){ return skyMask; }

    /** Contrail pixels without wide areas, input of the Hough transform. Do not change it. */
    public Mat getStreakMask(){ return streakMask; }

    /** All possible lines of the last frame with their shape check (working resolution). */
    public List<Candidate> getCandidates(){ return Collections.unmodifiableList(candidates); }

    /** Area of the shown contrails (working resolution, 255 = contrail). Do not change it. */
    public Mat getAreaMask(){ return areaMask; }
}
