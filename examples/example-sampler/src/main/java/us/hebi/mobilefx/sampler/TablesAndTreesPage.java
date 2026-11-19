package us.hebi.mobilefx.sampler;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.Region;

import java.util.List;
import java.util.function.Function;

import static us.hebi.mobilefx.sampler.SamplerPages.ROBOT_MODULES;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * A table view and a tree view of the robots' modules
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class TablesAndTreesPage {

    // the arm's modules in sortable columns, and the robots with their modules in a tree with the arm open
    static Region create() {
        var table = new TableView<ModuleStatus>();
        var arm = ROBOT_MODULES[0];
        for (int i = 1; i < arm.length; i++) {
            table.getItems().add(new ModuleStatus(arm[i], i <= 3 ? "T8-9" : "T5-4", 31.5 + 1.5 * i));
        }
        table.getColumns().addAll(List.of(tableColumn("Name", ModuleStatus::name), tableColumn("Family", ModuleStatus::family),
                tableColumn("°C", ModuleStatus::temperature)));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPrefHeight(260);
        var robots = new TreeItem<>("Robots");
        for (String[] robot : ROBOT_MODULES) {
            var item = new TreeItem<>(robot[0]);
            for (int i = 1; i < robot.length; i++) {
                item.getChildren().add(new TreeItem<>(robot[i]));
            }
            item.setExpanded(robot == arm);
            robots.getChildren().add(item);
        }
        var tree = new TreeView<>(robots);
        tree.setShowRoot(false);
        tree.setPrefHeight(320);
        return column(section("TableView"), table, section("TreeView"), tree);
    }

    private static <T> TableColumn<ModuleStatus, T> tableColumn(String name, Function<ModuleStatus, T> value) {
        var column = new TableColumn<ModuleStatus, T>(name);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        return column;
    }

    private record ModuleStatus(String name, String family, double temperature) {
    }

    private TablesAndTreesPage() {
    }

}
