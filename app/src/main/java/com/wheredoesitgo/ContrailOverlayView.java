package com.wheredoesitgo;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.wheredoesitgo.contrails.core.LineSegment;

import org.opencv.core.Point;

/** Transparent view on top of the camera preview, draws the detected contrails. */
public class ContrailOverlayView extends View{

    private static final boolean DRAW_FRAME_BORDER = false; //debug: shows where the analyzed frame lies on the screen

    private ContrailResult result; //last result, null until the first frame

    // ##### Paints #####
    private final Paint line_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint front_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float front_radius_px;

    public ContrailOverlayView(Context context, @Nullable AttributeSet attrs){
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density; //pixels per dp

        line_paint.setColor(Color.RED);
        line_paint.setStyle(Paint.Style.STROKE);
        line_paint.setStrokeWidth(3 * density);
        line_paint.setStrokeCap(Paint.Cap.ROUND);

        outline_paint.set(line_paint); //same settings as the line ...
        outline_paint.setColor(Color.BLACK); //... but black and wider, so the line is visible on white clouds too
        outline_paint.setStrokeWidth(6 * density);

        front_paint.setColor(Color.YELLOW);
        front_paint.setStyle(Paint.Style.FILL);
        front_radius_px = 7 * density;

        border_paint.setColor(Color.GREEN);
        border_paint.setStyle(Paint.Style.STROKE);
        border_paint.setStrokeWidth(2 * density);
    }

    /** Shows a new result. Call this on the UI thread. */
    public void setResult(ContrailResult result){
        this.result = result;
        invalidate(); //asks Android to call onDraw again
    }

    // ##### Drawing #####
    @Override
    protected void onDraw(@NonNull Canvas canvas){
        super.onDraw(canvas);
        if(result == null || result.frame_width == 0 || result.frame_height == 0) return;

        //same mapping as PreviewView with scaleType fillCenter
        float scale = Math.max((float) getWidth() / result.frame_width, (float) getHeight() / result.frame_height);
        float offset_x = (getWidth() - result.frame_width * scale) / 2f;
        float offset_y = (getHeight() - result.frame_height * scale) / 2f;

        if(DRAW_FRAME_BORDER){
            canvas.drawRect(offset_x, offset_y, offset_x + result.frame_width * scale, offset_y + result.frame_height * scale, border_paint);
        }

        for(int i = 0; i < result.contrails.size(); i++){
            LineSegment line = result.contrails.get(i);
            float x1 = offset_x + (float) line.x1 * scale;
            float y1 = offset_y + (float) line.y1 * scale;
            float x2 = offset_x + (float) line.x2 * scale;
            float y2 = offset_y + (float) line.y2 * scale;
            canvas.drawLine(x1, y1, x2, y2, outline_paint); //black outline first ...
            canvas.drawLine(x1, y1, x2, y2, line_paint);    //... red line on top

            Point front = result.fronts.get(i);
            if(front != null){ //null as long as the direction is not clear
                canvas.drawCircle(offset_x + (float) front.x * scale, offset_y + (float) front.y * scale, front_radius_px, front_paint);
            }
        }
    }
}
