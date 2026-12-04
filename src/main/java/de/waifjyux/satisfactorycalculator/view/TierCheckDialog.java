package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsTiers;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Switched to the logistics mode, but the belts / pipes of the world are too slow for the factory (user 2026-12-04:
 * Mk.1 in the world, mid game factory maxes them out). Tiers that can not carry the fastest machine connector are greyed
 * out; "Lay belts" lays the factory again with the picked ones (saved for the world), Cancel / Esc / a click outside
 * leaves the factory as it is (too small belts shown yellow).
 */
class TierCheckDialog extends Dialog {

    private final Transport[] belt = new Transport[1];
    private final Transport[] pipe = new Transport[1];

    // beltLimit / pipeLimit = what the factory was laid with, beltShort / pipeShort = some belt / pipe of that kind
    // is too small (also when every single connector would fit: then at least one tier more is suggested)
    TierCheckDialog(LogisticsTiers.Need beltNeed, LogisticsTiers.Need pipeNeed, Transport beltLimit, Transport pipeLimit,
                    boolean beltShort, boolean pipeShort, BiConsumer<Transport, Transport> onContinue) {
        setHeaderTitle(beltShort && pipeShort ? "Your belts and pipes are too slow here"
                : pipeShort ? "Your pipes are too slow here" : "Your belts are too slow here");
        setWidth("460px");
        setMaxWidth("96vw");
        addClassName("pl-tier-check");
        belt[0] = suggestion(beltNeed, beltLimit, beltShort, Transport.BELT_MK6);
        pipe[0] = suggestion(pipeNeed, pipeLimit, pipeShort, Transport.PIPE_MK2);

        Div body = new Div();
        if (beltShort) {
            body.add(why(beltNeed, beltLimit));
        }
        if (pipeShort) {
            body.add(why(pipeNeed, pipeLimit));
        }
        Span hint = new Span("Pick a faster one, the factory is laid again with it. Greyed out ones can not carry what "
                + "a single machine needs. Saved for your whole world (World → Your progress).");
        hint.addClassName("pl-tier-hint");
        body.add(hint);
        if (beltShort) {
            TierPicker picker = new TierPicker("Your belts", false, belt[0], t -> belt[0] = t);
            if (beltNeed.tier() != null) {
                picker.setMinimum(beltNeed.tier());
            }
            body.add(picker);
        }
        if (pipeShort) {
            TierPicker picker = new TierPicker("Your pipes", true, pipe[0], t -> pipe[0] = t);
            if (pipeNeed.tier() != null) {
                picker.setMinimum(pipeNeed.tier());
            }
            body.add(picker);
        }
        add(body);

        // Cancel / Esc / outside click: nothing happens, the factory stays with the too small belts
        Button cancel = new Button("Keep as it is", e -> close());
        cancel.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        cancel.setTooltipText("The factory stays with the slow belts (yellow), machines behind them run slower");
        Button go = new Button("Lay belts", e -> {
            close();
            onContinue.accept(beltShort ? belt[0] : beltLimit, pipeShort ? pipe[0] : pipeLimit);
        });
        go.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(cancel, go);
    }

    // the needed tier, at least one above the limit when the belts are short anyway (lines that can not be split)
    private static Transport suggestion(LogisticsTiers.Need need, Transport limit, boolean shortNow, Transport fastest) {
        if (!shortNow) {
            return limit;
        }
        Transport pick = limit;
        if (need.tier() != null && need.tier().getPerMinute() > pick.getPerMinute()) {
            pick = need.tier();
        } else {
            List<Transport> tiers = java.util.Arrays.stream(Transport.values())
                    .filter(t -> t.isFluid() == fastest.isFluid()).toList();
            int i = tiers.indexOf(limit);
            pick = i + 1 < tiers.size() ? tiers.get(i + 1) : limit;
        }
        return pick;
    }

    private static Span why(LogisticsTiers.Need need, Transport limit) {
        String text;
        if (LogisticsTiers.tooSmall(need, limit)) {
            text = "One " + need.machine().getMachine().getMachine().getName() + " alone moves "
                    + Format.number(need.perMinute()) + (need.resource().isFluid() ? " m³ " : " ")
                    + need.resource().getDisplayName() + " / min"
                    + ", a " + limit.getDisplayName() + " carries " + Format.number(limit.getPerMinute()) + " / min.";
        } else {
            text = "Some " + (limit.isFluid() ? "pipes" : "belts") + " of this factory need more than a "
                    + limit.getDisplayName() + " carries (" + Format.number(limit.getPerMinute()) + " / min).";
        }
        Span span = new Span(text);
        span.addClassName("pl-tier-check-why");
        span.getStyle().set("display", "block");
        return span;
    }
}
