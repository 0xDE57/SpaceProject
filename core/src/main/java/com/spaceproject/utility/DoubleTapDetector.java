package com.spaceproject.utility;

/**
 * Tracks tap timing for a single key/button to detect double-taps.
 */
public class DoubleTapDetector {
    
    private final SimpleTimer window;
    private int tapCount = 0;
    
    public DoubleTapDetector(long doubleTapTime) {
        window = new SimpleTimer(doubleTapTime);
    }
    
    /**
     * Call when the key/button is released.
     * @return true when a double-tap was detected
     */
    public boolean tapped() {
        //timeout, restart counting
        if (window.canDoEvent()) {
            tapCount = 0;
        }
        tapCount++;
        if (tapCount == 1) {
            //single tap, start window
            window.reset();
            return false;
        }
        //double tap
        tapCount = 0;
        return true;
    }
    
    public void cancel() {
        tapCount = 0;
    }
    
}
