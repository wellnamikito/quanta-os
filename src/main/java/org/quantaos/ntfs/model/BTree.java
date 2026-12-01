package org.quantaos.ntfs.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Регистронезависимый индекс имён каталога на B-дереве.
 *
 * <p>Вставка выполняется с упреждающим делением полного узла. При удалении
 * дерево строится заново из оставшихся записей: это сохраняет инварианты и
 * делает учебную реализацию компактной.</p>
 */
public final class BTree<K, V> implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final int t;
    private final Comparator<? super K> comparator;
    private Node<K, V> root;
    private int size;

    public BTree(int t, Comparator<? super K> comparator) {
        if (t < 2) {
            throw new IllegalArgumentException(
                    "B-tree degree must be at least 2"
            );
        }
        this.t = t;
        this.comparator = comparator;
        this.root = new Node<>(true);
    }

    public Optional<V> find(K key) {
        Node<K, V> node = root;
        while (true) {
            int index = index(node, key);
            if (index < node.keys.size()
                    && compare(key, node.keys.get(index).key()) == 0) {
                return Optional.of(node.keys.get(index).value());
            }
            if (node.leaf) {
                return Optional.empty();
            }
            node = node.children.get(index);
        }
    }

    public void put(K key, V value) {
        if (find(key).isPresent()) {
            throw new IllegalArgumentException("Имя уже существует: " + key);
        }
        if (root.keys.size() == 2 * t - 1) {
            Node<K, V> newRoot = new Node<>(false);
            newRoot.children.add(root);
            split(newRoot, 0);
            root = newRoot;
        }
        insertNonFull(root, new Entry<>(key, value));
        size++;
    }

    public boolean remove(K key) {
        List<Entry<K, V>> entries = entries();
        boolean removed = entries.removeIf(
                entry -> compare(entry.key(), key) == 0
        );
        if (!removed) {
            return false;
        }
        root = new Node<>(true);
        size = 0;
        for (Entry<K, V> entry : entries) {
            put(entry.key(), entry.value());
        }
        return true;
    }

    public List<Entry<K, V>> entries() {
        List<Entry<K, V>> result = new ArrayList<>();
        collect(root, result);
        return result;
    }

    public int size() {
        return size;
    }

    /**
     * Возвращает число реально созданных узлов, включая корень.
     * Каждый такой узел занимает блок 4096 байт в индексе каталога.
     */
    public int nodeCount() {
        return countNodes(root);
    }

    private void collect(Node<K, V> node, List<Entry<K, V>> result) {
        for (int i = 0; i < node.keys.size(); i++) {
            if (!node.leaf) {
                collect(node.children.get(i), result);
            }
            result.add(node.keys.get(i));
        }
        if (!node.leaf) {
            collect(node.children.get(node.keys.size()), result);
        }
    }

    private int countNodes(Node<K, V> node) {
        int count = 1;
        for (Node<K, V> child : node.children) {
            count += countNodes(child);
        }
        return count;
    }

    private void insertNonFull(Node<K, V> node, Entry<K, V> entry) {
        int index = index(node, entry.key());
        if (node.leaf) {
            node.keys.add(index, entry);
            return;
        }
        if (node.children.get(index).keys.size() == 2 * t - 1) {
            split(node, index);
            if (compare(entry.key(), node.keys.get(index).key()) > 0) {
                index++;
            }
        }
        insertNonFull(node.children.get(index), entry);
    }

    private void split(Node<K, V> parent, int childIndex) {
        Node<K, V> left = parent.children.get(childIndex);
        Node<K, V> right = new Node<>(left.leaf);
        Entry<K, V> middle = left.keys.get(t - 1);

        right.keys.addAll(new ArrayList<>(left.keys.subList(t, left.keys.size())));
        left.keys.subList(t - 1, left.keys.size()).clear();

        if (!left.leaf) {
            right.children.addAll(
                    new ArrayList<>(left.children.subList(t, left.children.size()))
            );
            left.children.subList(t, left.children.size()).clear();
        }
        parent.keys.add(childIndex, middle);
        parent.children.add(childIndex + 1, right);
    }

    private int index(Node<K, V> node, K key) {
        int low = 0;
        int high = node.keys.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (compare(node.keys.get(middle).key(), key) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private int compare(K first, K second) {
        return comparator.compare(first, second);
    }

    public record Entry<K, V>(K key, V value) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private static final class Node<K, V> implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;

        private final boolean leaf;
        private final List<Entry<K, V>> keys = new ArrayList<>();
        private final List<Node<K, V>> children = new ArrayList<>();

        private Node(boolean leaf) {
            this.leaf = leaf;
        }
    }
}
