package us.hebi.mobilefx.sampler.apps.charts;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;

import java.util.List;

/**
 * One mode of the Live Charts: its chart, its controls and its run
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
abstract class ChartMode {

    /** What the charts pane shows */
    abstract Node getChart();

    /** The group below the tabs */
    abstract ObservableValue<Node> controlsProperty();

    /** False where the mode cannot be started */
    ObservableValue<Boolean> canRunProperty() {
        return canRun;
    }

    void setCanRun(boolean value) {
        canRun.set(value);
    }

    /** The rows under the mode picker */
    List<Node> getTabs() {
        return List.of();
    }

    void setSelected(boolean selected) {
    }

    void setLandscape(boolean landscape) {
    }

    void onShow() {
    }

    void onHide() {
    }

    /** Also while it waits to start, as on a permission */
    abstract boolean isRunning();

    abstract void start();

    abstract void stop();

    private final BooleanProperty canRun = new SimpleBooleanProperty(true);

}
