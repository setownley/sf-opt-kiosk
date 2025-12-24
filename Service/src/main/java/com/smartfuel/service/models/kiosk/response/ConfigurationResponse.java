package com.smartfuel.service.models.kiosk.response;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.smartfuel.service.sqlite.models.Configuration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;

public class ConfigurationResponse extends BaseResponse implements List<Configuration>{

    private List<Configuration> list;

    public ConfigurationResponse(){
        list = new ArrayList<>();
    }

    @Override
    public int size() {
        return list.size();
    }

    @Override
    public boolean isEmpty() {
        return list.isEmpty();
    }

    @Override
    public boolean contains(@Nullable Object o) {
        return list.contains(o);
    }

    @NonNull
    @Override
    public Iterator<Configuration> iterator() {
        return list.iterator();
    }

    @NonNull
    @Override
    public Object[] toArray() {
        return list.toArray();
    }

    @NonNull
    @Override
    public <T> T[] toArray(@NonNull T[] a) {
        return list.toArray(a);
    }

    @Override
    public boolean add(Configuration configuration) {
        return list.add(configuration);
    }

    @Override
    public boolean remove(@Nullable Object o) {
        return list.remove(o);
    }

    @Override
    public boolean containsAll(@NonNull Collection<?> c) {
        return list.containsAll(c);
    }

    @Override
    public boolean addAll(@NonNull Collection<? extends Configuration> c) {
        return list.addAll(c);
    }

    @Override
    public boolean addAll(int index, @NonNull Collection<? extends Configuration> c) {
        return list.addAll(index, c);
    }

    @Override
    public boolean removeAll(@NonNull Collection<?> c) {
        return list.removeAll(c);
    }

    @Override
    public boolean retainAll(@NonNull Collection<?> c) {
        return list.retainAll(c);
    }

    @Override
    public void clear() {
        list.clear();
    }

    @Override
    public Configuration get(int index) {
        return list.get(index);
    }

    @Override
    public Configuration set(int index, Configuration element) {
        return list.set(index, element);
    }

    @Override
    public void add(int index, Configuration element) {
        list.add(index, element);
    }

    @Override
    public Configuration remove(int index) {
        return list.remove(index);
    }

    @Override
    public int indexOf(@Nullable Object o) {
        return list.indexOf(o);
    }

    @Override
    public int lastIndexOf(@Nullable Object o) {
        return list.lastIndexOf(o);
    }

    @NonNull
    @Override
    public ListIterator<Configuration> listIterator() {
        return list.listIterator();
    }

    @NonNull
    @Override
    public ListIterator<Configuration> listIterator(int index) {
        return list.listIterator(index);
    }

    @NonNull
    @Override
    public List<Configuration> subList(int fromIndex, int toIndex) {
        return list.subList(fromIndex, toIndex);
    }
}
