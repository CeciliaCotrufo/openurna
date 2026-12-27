package it.poliba.openurna.commission.nodes;

import java.util.List;
import java.util.function.Function;

/** All the scrutineer nodes, in order of index. */
public record ScrutineerNodes(List<ScrutineerNode> list) {

    public ScrutineerNodes {
        list = List.copyOf(list);
    }

    /** Asks every node the same question. A node that does not answer does not hide the others. */
    <S> List<NodeStatus<S>> ask(Function<ScrutineerNode, S> question, S withoutAnswer) {
        return list.stream().map(node -> {
            try {
                return new NodeStatus<>(node.index(), question.apply(node));
            } catch (NodeException e) {
                return new NodeStatus<>(node.index(), withoutAnswer);
            }
        }).toList();
    }
}
