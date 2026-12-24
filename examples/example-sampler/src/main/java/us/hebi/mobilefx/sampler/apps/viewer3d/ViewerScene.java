package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.beans.property.ObjectProperty;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.css.StyleablePropertyFactory;
import javafx.scene.Parent;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.paint.Color;

import java.util.List;

/**
 * The 3D view of the viewer. The grid and surface colors come from the stylesheet (viewer3d.css).
 */
final class ViewerScene extends SubScene {

    ViewerScene(Parent root) {
        super(root, 1, 1, true, SceneAntialiasing.BALANCED);
        getStyleClass().add("viewer3d-scene");
    }

    ObjectProperty<Color> gridColorProperty() {
        return (ObjectProperty<Color>) gridColor;
    }

    ObjectProperty<Color> surfaceColorProperty() {
        return (ObjectProperty<Color>) surfaceColor;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return FACTORY.getCssMetaData();
    }

    private static final StyleablePropertyFactory<ViewerScene> FACTORY = new StyleablePropertyFactory<>(SubScene.getClassCssMetaData());
    private final StyleableProperty<Color> gridColor = FACTORY.createStyleableColorProperty(this, "gridColor",
            "-viewer-grid-color", scene -> scene.gridColor, Color.BLACK);
    private final StyleableProperty<Color> surfaceColor = FACTORY.createStyleableColorProperty(this, "surfaceColor",
            "-viewer-surface-color", scene -> scene.surfaceColor, Color.BLACK);

}
