// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.effective;
import java.util.*;
import com.braintribe.devrock.model.artifact.effective.*;
import com.braintribe.model.artifact.compiled.*;
import com.braintribe.model.artifact.essential.ArtifactIdentification;
import com.braintribe.model.version.Version;

/** Detaches operational semantics, retaining dependency ranges but no origin/parent/import object graph. */
public final class EffectiveArtifacts {
 private EffectiveArtifacts() {}
 public static EffectiveArtifact from(CompiledArtifact source){
  if(source.getInvalid()||source.getDependencyManagementFailure()!=null)throw new IllegalArgumentException("Cannot project an incomplete compilation");
  var a=EffectiveArtifact.T.create();a.setArtifact(address(source));a.setPackaging(Objects.toString(source.getPackaging(),"jar"));a.setArchetype(source.getArchetype());
  if(source.getRelocation()!=null){var relocated=com.braintribe.model.artifact.declared.Relocation.from(source.getRelocation(),source.getGroupId(),source.getArtifactId(),source.getVersion().asString());a.setRelocation(EffectiveArtifactYaml.address(relocated.getGroupId()+":"+relocated.getArtifactId()+"#"+relocated.getVersion()));}
  for(var d:source.getDependencies())a.getDependencies().add(dependency(d));
  source.getExclusions().stream().sorted(Comparator.comparing(x->x.getGroupId()+":"+x.getArtifactId())).forEach(x->a.getExclusions().add(key(x)));
  for(var d:source.getDominants())a.getDominants().add(address(d));
  source.getArtifactRedirects().forEach((from,to)->{var r=EffectiveRedirect.T.create();r.setFrom(address(from));r.setTo(address(to));a.getRedirects().add(r);});
  a.getRedirects().sort(Comparator.comparing(r->EffectiveArtifactYaml.coordinate(r.getFrom())));return a;
 }
 private static EffectiveArtifactAddress address(CompiledArtifactIdentification id){return EffectiveArtifactYaml.address(id.getGroupId()+":"+id.getArtifactId()+"#"+id.getVersion().asString());}
 private static EffectiveArtifactAddress address(CompiledDependencyIdentification id){return EffectiveArtifactYaml.address(id.getGroupId()+":"+id.getArtifactId()+"#"+id.getVersion().asString());}
 private static EffectiveArtifactKey key(ArtifactIdentification id){return EffectiveArtifactYaml.key(id.getGroupId()+":"+id.getArtifactId());}
 private static EffectiveDependency dependency(CompiledDependency source){
  if(source.getInvalid())throw new IllegalArgumentException("Cannot project an invalid dependency");
  var d=EffectiveDependency.T.create();var selector=EffectiveDependencySelector.T.create();var address=address(source);selector.setGroupId(address.getGroupId());selector.setArtifactId(address.getArtifactId());selector.setVersion(address.getVersion());selector.setScope(Objects.toString(source.getScope(),"compile"));selector.setType(Objects.toString(source.getType(),"jar"));selector.setClassifier(source.getClassifier());d.setSelector(selector);d.setOptional(source.getOptional());d.setVersionIsNegotiable(source.getVersionIsNegotiable());
  source.getExclusions().stream().sorted(Comparator.comparing(x->x.getGroupId()+":"+x.getArtifactId())).forEach(x->d.getExclusions().add(key(x)));d.getTags().addAll(new TreeSet<>(source.getTags()));
  source.getParts().entrySet().stream().sorted(Comparator.comparing(e->e.getKey().asString())).forEach(e->{var p=EffectivePart.T.create();p.setClassifier(e.getKey().getClassifier());p.setType(e.getKey().getType());p.setValue(e.getValue());d.getParts().add(p);});
  for(var instruction:source.getProcessingInstructions()){var p=EffectiveInstruction.T.create();p.setTarget(instruction.getTarget());p.setData(instruction.getData());d.getProcessingInstructions().add(p);}return d;
 }
 /** Reconstitutes dependency-walk semantics, without inventing a parent/import or build-property graph. */
 public static CompiledArtifact compiled(EffectiveArtifact source){
  Objects.requireNonNull(source.getArtifact(),"Artifact identity required");var id=source.getArtifact();
  var a=CompiledArtifact.T.create();a.setGroupId(id.getGroupId());a.setArtifactId(id.getArtifactId());a.setVersion(Version.parse(id.getVersion()));a.setPackaging(Objects.toString(source.getPackaging(),"jar"));a.setArchetype(source.getArchetype());
  var origin=com.braintribe.model.artifact.declared.DeclaredArtifact.T.create();origin.setGroupId(a.getGroupId());origin.setArtifactId(a.getArtifactId());origin.setVersion(id.getVersion());origin.setPackaging(a.getPackaging());a.setOrigin(origin);a.setPreEvaluatedArtifact(origin);
  if(source.getRelocation()!=null){var target=source.getRelocation();var relocation=com.braintribe.model.artifact.declared.Relocation.T.create();relocation.setGroupId(target.getGroupId());relocation.setArtifactId(target.getArtifactId());relocation.setVersion(target.getVersion());a.setRelocation(relocation);}
  for(var d:source.getDependencies())a.getDependencies().add(compiled(d,a));
  for(var d:source.getManagedDependencies())a.getManagedDependencies().add(compiled(d,a));
  for(var x:source.getExclusions())a.getExclusions().add(ArtifactIdentification.create(x.getGroupId(),x.getArtifactId()));
  for(var d:source.getDominants())a.getDominants().add(compiled(d));
  for(var r:source.getRedirects())a.getArtifactRedirects().put(compiled(r.getFrom()),compiled(r.getTo()));return a;
 }
 private static CompiledDependencyIdentification compiled(EffectiveArtifactAddress a){return CompiledDependencyIdentification.parse(a.getGroupId()+":"+a.getArtifactId()+"#"+a.getVersion());}
 private static CompiledDependency compiled(EffectiveDependency source,CompiledArtifact owner){
  var selector=Objects.requireNonNull(source.getSelector(),"Dependency selector required");var id=compiled(selector);var d=CompiledDependency.T.create();d.setGroupId(id.getGroupId());d.setArtifactId(id.getArtifactId());d.setVersion(id.getVersion());d.setScope(Objects.toString(selector.getScope(),"compile"));d.setType(Objects.toString(selector.getType(),"jar"));d.setClassifier(selector.getClassifier());d.setOrigin(owner);d.setOptional(source.getOptional());d.setVersionIsNegotiable(source.getVersionIsNegotiable());
  for(var x:source.getExclusions())d.getExclusions().add(ArtifactIdentification.create(x.getGroupId(),x.getArtifactId()));d.getTags().addAll(source.getTags());
  for(var part:source.getParts())d.getParts().put(com.braintribe.model.artifact.essential.PartIdentification.create(part.getClassifier(),part.getType()),part.getValue());
  for(var p:source.getProcessingInstructions()){var instruction=com.braintribe.model.artifact.declared.ProcessingInstruction.T.create();instruction.setTarget(p.getTarget());instruction.setData(p.getData());d.getProcessingInstructions().add(instruction);}return d;
 }
 public static boolean hasStableCompilationInputs(CompiledArtifact source){return fixed(source,Collections.newSetFromMap(new IdentityHashMap<>()));}
 private static boolean fixed(CompiledArtifact a,Set<CompiledArtifact> seen){
  if(a.getVersion()==null||a.getVersion().asString().endsWith("-SNAPSHOT"))return false;
  if(!seen.add(a))return true;
  if(a.getParent()!=null){if(!(a.getParent().getVersion() instanceof Version)||a.getParentSolution()==null||a.getParentSolution().getSolution()==null||!fixed(a.getParentSolution().getSolution(),seen))return false;}
  for(var d:a.getImports())if(!(d.getVersion() instanceof Version))return false;
  for(var imported:a.getImportSolutions())if(imported.getSolution()==null||!fixed(imported.getSolution(),seen))return false;
  return true;
 }
}
