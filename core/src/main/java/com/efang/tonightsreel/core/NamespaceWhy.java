package com.efang.tonightsreel.core;

import java.util.List;

// A bar on the GUI. Value is what is added to the score, tags are the users affinities
public record NamespaceWhy(Namespace namespace, double value, List<TagAffinity> tags) {
}
