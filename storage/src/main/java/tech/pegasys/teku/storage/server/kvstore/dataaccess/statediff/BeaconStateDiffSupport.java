/*
 * Copyright (c) 2026 Consensys Incorporated. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */

package tech.pegasys.teku.storage.server.kvstore.dataaccess.statediff;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import tech.pegasys.teku.infrastructure.ssz.schema.SszFieldName;
import tech.pegasys.teku.infrastructure.statediff.TreeDiffApplier;
import tech.pegasys.teku.infrastructure.statediff.TreeDiffer;
import tech.pegasys.teku.infrastructure.unsigned.UInt64;
import tech.pegasys.teku.spec.Spec;
import tech.pegasys.teku.spec.SpecMilestone;
import tech.pegasys.teku.spec.datastructures.state.beaconstate.BeaconStateSchema;
import tech.pegasys.teku.spec.datastructures.state.beaconstate.common.BeaconStateFields;

/**
 * Binds the generic tree diff engine to beacon states: picks the state schema in effect at a slot
 * and the fields stored as uint64 element deltas ({@code balances} and, from Altair, {@code
 * inactivity_scores}) and those diffed as queues: from Electra the pending deposits, partial
 * withdrawals and consolidations, which the state transition only pops from the front of and
 * appends to, and from Gloas the builder pending withdrawals, a queue as well, and the PTC window
 * and builder pending payments, vectors whose entries move an epoch towards the front each epoch.
 *
 * <p>Callers diff {@code state.getBackingNode()} trees and rebuild states with {@code
 * schema.createFromBackingNode(tree)}. A diff is only meaningful between trees of the same schema,
 * so a base from another milestone (see {@link #sameMilestone}) needs a snapshot instead.
 *
 * <p>Differs and appliers are memoized per milestone. An applier takes the supernode source of each
 * application as an argument, so one serves every reader.
 */
public class BeaconStateDiffSupport {

  /**
   * The fields stored as uint64 element deltas. Part of the stored format, not a hint: a chain that
   * holds the deltas of a field rejects a later node that stores the field any other way. Adding a
   * field is compatible with the nodes already stored. Removing one is not: every node written
   * after the removal on top of a node written before it could not be read. Any change of values is
   * stored correctly, only in more bytes the less the values resemble those of the base. A field
   * listed here has to be a uint64 list in every milestone that has it, which the differ of the
   * milestone checks when it is first built.
   */
  private static final SszFieldName[] DELTA_FIELDS = {
    BeaconStateFields.BALANCES, BeaconStateFields.INACTIVITY_SCORES
  };

  /**
   * The fields the differ looks at as queues. A hint only: it changes how a diff is found, never
   * what reading one takes. A field found shifted is stored as copies of the base's elements, which
   * are entries any reader applies, each written only for an element found equal to one of the
   * base; a field that changed in any other way is stored as if it were not listed. Fields can be
   * added and removed freely, and nodes written with different lists form one chain. A field listed
   * here has to be a list or vector with a tree node per element in every milestone that has it,
   * which the differ of the milestone checks when it is first built.
   */
  private static final SszFieldName[] QUEUE_FIELDS = {
    BeaconStateFields.PENDING_DEPOSITS,
    BeaconStateFields.PENDING_PARTIAL_WITHDRAWALS,
    BeaconStateFields.PENDING_CONSOLIDATIONS,
    BeaconStateFields.BUILDER_PENDING_WITHDRAWALS,
    BeaconStateFields.BUILDER_PENDING_PAYMENTS,
    BeaconStateFields.PTC_WINDOW
  };

  private final Spec spec;
  private final Map<SpecMilestone, TreeDiffer> differs = new ConcurrentHashMap<>();
  private final Map<SpecMilestone, TreeDiffApplier> appliers = new ConcurrentHashMap<>();

  public BeaconStateDiffSupport(final Spec spec) {
    this.spec = spec;
  }

  public TreeDiffer differFor(final UInt64 slot) {
    return differs.computeIfAbsent(
        milestoneAt(slot),
        milestone -> {
          final BeaconStateSchema<?, ?> schema = schemaFor(slot);
          return new TreeDiffer(
              schema, deltaFieldIndices(schema), fieldIndices(schema, QUEUE_FIELDS));
        });
  }

  public TreeDiffApplier applierFor(final UInt64 slot) {
    return appliers.computeIfAbsent(
        milestoneAt(slot), milestone -> new TreeDiffApplier(schemaFor(slot)));
  }

  public BeaconStateSchema<?, ?> schemaFor(final UInt64 slot) {
    return spec.atSlot(slot).getSchemaDefinitions().getBeaconStateSchema();
  }

  public IntSet deltaFieldIndices(final BeaconStateSchema<?, ?> schema) {
    return fieldIndices(schema, DELTA_FIELDS);
  }

  private static IntSet fieldIndices(
      final BeaconStateSchema<?, ?> schema, final SszFieldName[] fields) {
    final IntSet indices = new IntOpenHashSet();
    for (final SszFieldName field : fields) {
      final int index = schema.getFieldIndex(field);
      if (index >= 0) {
        indices.add(index);
      }
    }
    return IntSets.unmodifiable(indices);
  }

  public boolean sameMilestone(final UInt64 slotA, final UInt64 slotB) {
    return milestoneAt(slotA) == milestoneAt(slotB);
  }

  private SpecMilestone milestoneAt(final UInt64 slot) {
    return spec.atSlot(slot).getMilestone();
  }
}
