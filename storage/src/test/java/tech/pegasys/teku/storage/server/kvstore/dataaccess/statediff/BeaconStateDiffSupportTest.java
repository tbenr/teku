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

import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tech.pegasys.teku.infrastructure.unsigned.UInt64;
import tech.pegasys.teku.spec.Spec;
import tech.pegasys.teku.spec.SpecMilestone;
import tech.pegasys.teku.spec.TestSpecFactory;

class BeaconStateDiffSupportTest {

  /**
   * The differ of a milestone checks, when it is built, that every delta and queue field the state
   * of that milestone has is of the shape its declaration needs. A node builds it on the first diff
   * of the milestone, so a milestone that changes one of those fields has to fail here instead.
   */
  @ParameterizedTest
  @EnumSource(SpecMilestone.class)
  void declaredFieldsHaveTheShapeTheirDeclarationNeedsInEveryMilestone(
      final SpecMilestone milestone) {
    final Spec spec = TestSpecFactory.createMinimal(milestone);
    final BeaconStateDiffSupport support = new BeaconStateDiffSupport(spec);

    assertThatCode(() -> support.differFor(UInt64.ZERO)).doesNotThrowAnyException();
  }
}
