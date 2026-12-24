package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.incubator.store.MobileStore;

/**
 * Shows the calls of {@code MobileStore}. It asks for the review prompt of the system and opens the store page of the
 * app. The label shows whether the request was handled or why it was not, and the thread of the callback.
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
class StorePage extends VBox {

    StorePage() {
        super(24);
        Button review = new Button("Request review");
        review.setOnAction(event -> requestReview());
        Button listing = new Button("Open store page");
        listing.setOnAction(event -> openStoreListing());

        said.setWrapText(true);
        said.setText(MobileStore.isAvailable() ? "can ask for a review" : "cannot ask for a review");
        getChildren().addAll(new FlowPane(12, 12, review, listing), said);
    }

    private void requestReview() {
        showResult("review asked");
        MobileStore.requestReview().whenComplete((done, error) -> {
            String text = (error == null ? "review handled" : "review " + error.getMessage()) + ", thread " + Thread.currentThread().getName();
            Platform.runLater(() -> showResult(text));
        });
    }

    private void openStoreListing() {
        try {
            MobileStore.openStoreListing();
            showResult("store page asked");
        } catch (IllegalStateException e) {
            showResult("store page " + e.getMessage());
        }
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

}
