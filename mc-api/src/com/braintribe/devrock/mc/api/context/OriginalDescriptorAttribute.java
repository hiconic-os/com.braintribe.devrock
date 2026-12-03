// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;
import com.braintribe.common.attribute.TypeSafeAttribute;
/** Internal compilation of parent/BOM declarations needs their original model, not a dependency-walk projection. */
public interface OriginalDescriptorAttribute extends TypeSafeAttribute<Boolean> {
 static boolean required(OperationContext operation){
  if(Boolean.TRUE.equals(operation.attributes().findOrNull(OriginalDescriptorAttribute.class)))return true;
  var walk=operation.attributes().findOrNull(TransitiveWalkAttribute.class);
  return walk!=null&&(operation.attributes().findOrNull(ClasspathWalkAttribute.class)==null||walk.includeParentDependencies()||walk.includeImportDependencies());
 }
}
