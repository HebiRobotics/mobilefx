package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.MapChangeListener;
import javafx.scene.control.IndexRange;
import javafx.scene.control.TextInputControl;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;

/**
 * iOS's inline prediction in the placeholder's color, as UIKit draws it. The host puts the predicted rest of the word
 * into the control's properties. The skin's text paints that range in the prompt text fill through its own selection
 * range. The skins set that range only for the control's selection, which is empty while there is a prediction. So
 * the highlight, handles, and caret stay as they are.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class PredictionPainter {

    // us.hebi.mobilefx.host.ControlText.PREDICTION_PROPERTY, the same
    static final String PREDICTION_PROPERTY = "mobilefx.controls.prediction";

    /**
     * @param selectionFill what the skin binds the text's selection fill to
     */
    PredictionPainter(TextInputControl control, Text text, ObservableValue<Paint> selectionFill, ObservableValue<Paint> promptFill) {
        this.control = control;
        this.text = text;
        this.selectionFill = selectionFill;
        prediction.set(control.getProperties().get(PREDICTION_PROPERTY) instanceof IndexRange range ? range : null);
        text.selectionFillProperty().unbind();
        text.selectionFillProperty().bind(Bindings.createObjectBinding(() -> getVisibleRange() != null ? promptFill.getValue() : selectionFill.getValue(),
                prediction, control.selectionProperty(), control.lengthProperty(), selectionFill, promptFill));
        control.getProperties().addListener(predicted);
        control.selectionProperty().addListener(mirrored);
        control.lengthProperty().addListener(mirrored);
        // TextFieldSkin sets it when the selection changes, and TextAreaSkin with every layout
        text.selectionEndProperty().addListener(mirrored);
        paint();
    }

    void dispose() {
        control.getProperties().removeListener(predicted);
        control.selectionProperty().removeListener(mirrored);
        control.lengthProperty().removeListener(mirrored);
        text.selectionEndProperty().removeListener(mirrored);
        text.selectionFillProperty().unbind();
        text.selectionFillProperty().bind(selectionFill);
        if (getVisibleRange() != null) {
            text.setSelectionStart(-1);
            text.setSelectionEnd(-1);
        }
    }

    // null without a prediction or while the user selects
    private IndexRange getVisibleRange() {
        IndexRange range = prediction.get();
        return range != null && control.getSelection().getLength() == 0 && range.getEnd() <= control.getLength() ? range : null;
    }

    private void paint() {
        IndexRange range = getVisibleRange();
        if (range != null && (text.getSelectionStart() != range.getStart() || text.getSelectionEnd() != range.getEnd())) {
            text.setSelectionStart(range.getStart());
            text.setSelectionEnd(range.getEnd());
        }
    }

    private void updatePrediction() {
        boolean painted = getVisibleRange() != null;
        prediction.set(control.getProperties().get(PREDICTION_PROPERTY) instanceof IndexRange range ? range : null);
        if (painted && getVisibleRange() == null) {
            text.setSelectionStart(-1);
            text.setSelectionEnd(-1);
        }
        paint();
    }

    private final TextInputControl control;
    private final Text text;
    private final ObservableValue<Paint> selectionFill;
    private final ObjectProperty<IndexRange> prediction = new SimpleObjectProperty<>();
    private final MapChangeListener<Object, Object> predicted = change -> {
        if (PREDICTION_PROPERTY.equals(change.getKey())) {
            updatePrediction();
        }
    };
    private final ChangeListener<Object> mirrored = (property, old, now) -> paint();

}
