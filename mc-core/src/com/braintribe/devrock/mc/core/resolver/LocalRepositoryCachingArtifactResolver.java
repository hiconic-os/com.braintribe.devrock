// ============================================================================
// Copyright BRAINTRIBE TECHNOLOGY GMBH, Austria, 2002-2022
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
// ============================================================================
package com.braintribe.devrock.mc.core.resolver;

import com.braintribe.devrock.mc.api.context.*;


import com.braintribe.devrock.mc.api.resolver.PreparedArtifactDataResolver;
import com.braintribe.model.artifact.compiled.CompiledArtifact;
import com.braintribe.devrock.mc.api.resolver.DirectCacheArtifactDataResolution;
import com.braintribe.devrock.mc.api.resolver.BulkArtifactDataResolver;
import com.braintribe.devrock.mc.api.resolver.CachePartTransfer;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.checkerframework.checker.nullness.qual.Nullable;

import com.braintribe.cc.lcd.EqProxy;
import com.braintribe.cfg.Configurable;
import com.braintribe.cfg.LifecycleAware;
import com.braintribe.cfg.Required;
import com.braintribe.common.attribute.AttributeContext;
import com.braintribe.common.lcd.Pair;
import com.braintribe.devrock.mc.api.commons.ArtifactAddressBuilder;
import com.braintribe.devrock.mc.api.commons.VersionInfo;
import com.braintribe.devrock.mc.api.repository.local.ArtifactPartResolverPersistenceDelegate;
import com.braintribe.devrock.mc.api.repository.local.PartAvailability;
import com.braintribe.devrock.mc.api.repository.local.PartAvailabilityAccess;
import com.braintribe.devrock.mc.api.resolver.ArtifactDataResolution;
import com.braintribe.devrock.mc.core.commons.Downloads;
import com.braintribe.devrock.mc.core.commons.FileCommons;
import com.braintribe.devrock.mc.core.commons.PartReflectionCommons;
import com.braintribe.devrock.mc.core.declared.commons.HashComparators;
import com.braintribe.devrock.model.mc.reason.InaccessiblePart;
import com.braintribe.devrock.model.mc.reason.MetaDataDownloadFailed;
import com.braintribe.devrock.model.mc.reason.PartReflectionFailure;
import com.braintribe.devrock.model.mc.reason.UnaccessibleArtifactVersions;
import com.braintribe.devrock.model.mc.reason.UnresolvedPart;
import com.braintribe.exception.Exceptions;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.gm.model.reason.Reason;
import com.braintribe.gm.model.reason.ReasonException;
import com.braintribe.gm.model.reason.Reasons;
import com.braintribe.gm.model.reason.essential.InternalError;
import com.braintribe.gm.model.reason.essential.NotFound;
import com.braintribe.gm.reason.TemplateReasons;
import com.braintribe.logging.Logger;
import com.braintribe.marshaller.artifact.maven.metadata.DeclaredMavenMetaDataMarshaller;
import com.braintribe.model.artifact.compiled.CompiledArtifactIdentification;
import com.braintribe.model.artifact.compiled.CompiledPartIdentification;
import com.braintribe.model.artifact.consumable.PartReflection;
import com.braintribe.model.artifact.essential.ArtifactIdentification;
import com.braintribe.model.artifact.essential.PartIdentification;
import com.braintribe.model.artifact.maven.meta.MavenMetaData;
import com.braintribe.model.artifact.maven.meta.Versioning;
import com.braintribe.model.resource.FileResource;
import com.braintribe.model.version.Version;
import com.braintribe.utils.collection.impl.AttributeContexts;
import com.braintribe.utils.lcd.IOTools;
import com.braintribe.utils.lcd.LazyInitialized;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;

/**
 * the *beast* - the nexus of the resolving
 * 
 * @author pit/dirk
 *
 */
public class LocalRepositoryCachingArtifactResolver implements ReflectedArtifactResolver, com.braintribe.devrock.mc.api.resolver.BulkPartResolver, LifecycleAware {
	private static final Logger logger = Logger.getLogger(LocalRepositoryCachingArtifactResolver.class);
	public static final int MAX_THREADS = 20;
	private final List<ArtifactPartResolverPersistenceDelegate> delegates = new ArrayList<>();
	
	private final LoadingCache<EqProxy<CompiledArtifactIdentification>, List<PartAvailabilityAccess>> partAvailabilityAccessCache;
	private final LoadingCache<EqProxy<ArtifactIdentification>, Set<EqProxy<Version>>> localVersionsCache;
	private static 	DeclaredMavenMetaDataMarshaller metadataMarshaller = new DeclaredMavenMetaDataMarshaller();
	
	private File localRepository;
	private Function<File,ReadWriteLock> lockProvider;
	private ExecutorService es;
	private int maxThreads = MAX_THREADS;
	
	public LocalRepositoryCachingArtifactResolver() {
		localVersionsCache = Caffeine.newBuilder().build( this::loadLocalMetaData);
		partAvailabilityAccessCache = Caffeine.newBuilder().build( this::loadPartAvailabilityAccesses);
	}

	@Configurable
	public void setMaxThreads(int maxThreads) {
		this.maxThreads = maxThreads;
	}
	
	/**
	 * @param root - the {@link File} pointing to the root of the local repository
	 */
	@Configurable @Required
	public void setLocalRepository(File root) {
		this.localRepository = root;
	}

	@Configurable @Required
	public void setLockProvider(Function<File, ReadWriteLock> lockProvider) {
		this.lockProvider = lockProvider;
	}
	
	/**
	 * @param delegates - the {@link ArtifactPartResolverPersistenceDelegate} that reflect all repositories 
	 */
	@Configurable  @Required
	public void setDelegates(List<ArtifactPartResolverPersistenceDelegate> delegates) {			
		this.delegates.addAll(delegates);
	}
	
	@Override
	public void postConstruct() {
		for (var delegate : delegates) if (delegate.resolver() instanceof PreparedArtifactDataResolver prepared) prepared.configureCache(localRepository,lockProvider);
		es = Executors.newFixedThreadPool( Math.max( delegates.size(), maxThreads));		
	}

	@Override
	public void preDestroy() {
		if (es != null) {
			es.shutdown();
		}
	}
	
	/**
	 * function to test whether a local version exists for the artifact 
	 * @param artifactIdentification the {@link ArtifactIdentification} 
	 * @param version - the {@link Version} to look for
	 * @return - true if exists locally, false otherwise
	 */
	private boolean doesLocalVersionExist( ArtifactIdentification artifactIdentification, Version version) {
		EqProxy<ArtifactIdentification> aiKey = HashComparators.artifactIdentification.eqProxy(artifactIdentification);
		EqProxy<Version> versionKey = HashComparators.version.eqProxy( version);				
		return localVersionsCache.get(aiKey).contains(versionKey);		
	}


	/**
	 * loader function for {@link PartAvailabilityAccess}
	 * @param eqProxy - the {@link EqProxy} of a {@link CompiledArtifactIdentification}
	 * @return - a {@link List} of created {@link PartAvailabilityAccess} that can handle the artifact's parts
	 */
	private List<PartAvailabilityAccess> loadPartAvailabilityAccesses( EqProxy<CompiledArtifactIdentification> eqProxy) { return loadPartAvailabilityAccesses(eqProxy, OperationContext.create()); }

	private List<PartAvailabilityAccess> loadPartAvailabilityAccesses( EqProxy<CompiledArtifactIdentification> eqProxy, OperationContext operation){
			
		List<PartAvailabilityAccess> accesses = new ArrayList<>( delegates.size());
				
		CompiledArtifactIdentification cai = eqProxy.get();
		for (ArtifactPartResolverPersistenceDelegate delegate : delegates) {
			// if delegation entry is not relevant for this artifact, skip
			if (!delegate.artifactFilter().matches( cai)) {
				continue;
			}
			accesses.add( delegate.createPartAvailabilityAccess(cai, localRepository, lockProvider, this::doesLocalVersionExist, operation));
		}
		return accesses;	
	}
	
	private <T> Future<T> submit(Callable<T> callable) {
		AttributeContext ac = AttributeContexts.peek();
		
		Future<T> future = es.submit(() -> {
			AttributeContexts.push(ac);
			try {
				return callable.call();
			}
			finally {
				AttributeContexts.pop();
			}
		});
		
		return future;
	}
	
	private record EffectiveDelegates(List<ArtifactPartResolverPersistenceDelegate> dominantDelegates, List<ArtifactPartResolverPersistenceDelegate> normalDelegates) {}
	
	private EffectiveDelegates determineEffectiveDelegates(ArtifactIdentification artifactIdentification) {
		List<ArtifactPartResolverPersistenceDelegate> dominantDelegates = new LinkedList<>();
		List<ArtifactPartResolverPersistenceDelegate> normalDelegates = new LinkedList<>();
		
		for (ArtifactPartResolverPersistenceDelegate delegate: delegates) {
			// the delegate's not relevant for this artifact, skip it
			if (!delegate.artifactFilter().matches(artifactIdentification)) { 
				continue;
			}		

			if (delegate.repositoryDominanceFilter().matches(artifactIdentification)) {
				dominantDelegates.add(delegate);
			}
			else {
				normalDelegates.add(delegate);
			}
		}
		
		return new EffectiveDelegates(dominantDelegates, normalDelegates);
	}
	
	/**
	 * loader function for Caffeine cache  of the VersionInfo
	 * @param eqProxy - the {@link EqProxy} that wraps the {@link ArtifactIdentification}
	 */
	private Maybe<List<VersionInfo>> loadVersions( EqProxy<ArtifactIdentification> eqProxy, OperationContext operation){
				
		// basic idea is that only the maven-metadata (source of the versions) of the dominant repository are really instantly resolved
		// and recessive repositories (any non-dominant repository) are only resolved if no dominant repository was able to answer
		// 
		ArtifactIdentification artifactIdentification = eqProxy.get();
		
		EffectiveDelegates effectiveDelegates = determineEffectiveDelegates(artifactIdentification);
		
		for (ArtifactPartResolverPersistenceDelegate delegate: effectiveDelegates.dominantDelegates()) {
			Maybe<List<VersionInfo>> versionsMaybe = acquireVersionInfo(artifactIdentification, delegate, operation);
			
			if (versionsMaybe.isUnsatisfied())
				return TemplateReasons.build(UnaccessibleArtifactVersions.T) //
					.assign(UnaccessibleArtifactVersions::setArtifact, artifactIdentification) //
					.cause(versionsMaybe.whyUnsatisfied()) //
					.toMaybe();
			
			List<VersionInfo> versions = versionsMaybe.get();
			
			if (!versions.isEmpty())
				return versionsMaybe;
		}
		
		List<Pair<Future<Maybe<List<VersionInfo>>>, Integer>> futures = new ArrayList<>(delegates.size());
		
		for (ArtifactPartResolverPersistenceDelegate delegate: effectiveDelegates.normalDelegates()) {
			Future<Maybe<List<VersionInfo>>> future = submit(() -> acquireVersionInfo(artifactIdentification, delegate, operation));
			futures.add(Pair.of(future, null));
		}
		
		ExceptionCollector exceptionCollector = new ExceptionCollector("Error while resolving maven-metadata for: " + artifactIdentification.asString());
		
		var lazyReason = new LazyInitialized<UnaccessibleArtifactVersions>(() -> {
			return TemplateReasons.build(UnaccessibleArtifactVersions.T) //
					.assign(UnaccessibleArtifactVersions::setArtifact, artifactIdentification) //
					.toReason();
		}); 
		
		// create a merged view on the avaiable versions of the recessive repos
		Map<EqProxy<Version>, BasicVersionInfo> map = new HashMap<>();
		
		for (Pair<Future<Maybe<List<VersionInfo>>>, Integer> futureAndDominance: futures) {
			try {
				Future<Maybe<List<VersionInfo>>> future = futureAndDominance.first();
				Maybe<List<VersionInfo>> versionInfosMaybe = future.get(); // get and eventually wait for retrieval
				
				if (versionInfosMaybe.isUnsatisfied()) {
					lazyReason.get().getReasons().add(versionInfosMaybe.whyUnsatisfied());
					continue;
				}
				
				List<VersionInfo> versionInfos = versionInfosMaybe.get();
				
				if (versionInfos.isEmpty())
					continue;
				
				for (VersionInfo versionInfo: versionInfos) {
					Version version = versionInfo.version();
					BasicVersionInfo mergedVersionInfo = map.computeIfAbsent( HashComparators.version.eqProxy(version), k -> new BasicVersionInfo(version));

					for (String repositoryId: versionInfo.repositoryIds())
						mergedVersionInfo.add(repositoryId);							
				}

			} catch (Exception e) {
				exceptionCollector.collect(e);
			}
		}

		exceptionCollector.throwIfNotEmpty();
		
		if (lazyReason.isInitialized())
			return lazyReason.get().asMaybe();
		
		// return a ascending sorted list
		List<VersionInfo> infos = new ArrayList<>( map.values());
		Collections.sort(infos);

		return Maybe.complete(infos);
	}
	

	/**
	 * simple class to collect exceptions during a process 
	 * @author pit / dirk
	 *
	 */
	private class ExceptionCollector {
		private List<Throwable> exceptions;
		private final String message;
		
		public ExceptionCollector(String message) {
			super();
			this.message = message;
		}

		public void collect(Throwable e) {
			if (exceptions == null)
				exceptions = new LinkedList<>();
			
			exceptions.add(e);
		}
		
		public void throwIfNotEmpty() {
			int size = exceptions != null? exceptions.size(): 0;
			
			switch (size) {
			case 0:
				return;
			case 1:
				throw Exceptions.unchecked(exceptions.get(0), message + " Caused by: " + exceptions.get(0).getMessage());
			default:
				RuntimeException e = new RuntimeException(
						message + " Caused by: " + exceptions.stream().map(Throwable::getMessage).collect(Collectors.joining("; ")));
				exceptions.forEach(e::addSuppressed);
				throw e;
			}
		}
	}
	
	private Maybe<List<VersionInfo>> acquireVersionInfo(ArtifactIdentification artifactIdentification, ArtifactPartResolverPersistenceDelegate delegate, OperationContext operation) {
		Maybe<List<VersionInfo>> unfilteredResultMaybe = acquireUnfilteredVersionInfo(artifactIdentification, delegate, operation);
		
		if (unfilteredResultMaybe.isUnsatisfied())
			return unfilteredResultMaybe.whyUnsatisfied().asMaybe();
		
		List<VersionInfo> unfilteredResult = unfilteredResultMaybe.get();
		
		return Maybe.complete(unfilteredResult.stream() //
				.filter(version -> isVersionReallyAvailable(version, artifactIdentification, delegate)) //
				.collect(Collectors.toList()));
	}

	// TODO this logic (filtering versions available for given delegate based on the delegate's filtere) is only tested by jinni tests, but not MC tests
	private boolean isVersionReallyAvailable(VersionInfo version, ArtifactIdentification artId, ArtifactPartResolverPersistenceDelegate delegate) {
		return delegate.artifactFilter().matches(CompiledArtifactIdentification.from(artId, version.version()));
	}

	private Maybe<List<VersionInfo>> acquireUnfilteredVersionInfo(ArtifactIdentification artifactIdentification, ArtifactPartResolverPersistenceDelegate delegate, OperationContext operation) {
		if (delegate.isCachable()) {
			Duration duration = delegate.updateInterval();
			MavenMetaData metadata = ensureMetaData(artifactIdentification, metadataMarshaller, delegate, duration, operation);
			// construct the overview entry
			if (metadata != null) {
				List<VersionInfo> versionInfos = new ArrayList<>();
				
				Versioning versioning = metadata.getVersioning();
				
				if (versioning != null) {
					for (Version version : versioning.getVersions()) {
						BasicVersionInfo versionInfo = new BasicVersionInfo(version);
						versionInfo.add( delegate.repositoryId());
						versionInfos.add(versionInfo);
					}
				}
				
				return Maybe.complete(versionInfos);
			}
		}
		else {
			return delegate.resolver().getVersionsReasoned(artifactIdentification, operation);
		}
		
		return Maybe.complete(Collections.emptyList());
	}
	
	/**
	 * make sure that a maven metadata file is correctly present, updated et al 
	 */
	private MavenMetaData ensureMetaData(ArtifactIdentification artifactIdentification, DeclaredMavenMetaDataMarshaller metadataMarshaller,
			ArtifactPartResolverPersistenceDelegate delegate, Duration duration, OperationContext operation) {
		logger.trace("ensuring metadata for " + ArtifactIdentification.asString(artifactIdentification) + " for " + delegate.repositoryId());
		// Prepare outside the metadata file lock. The selected repository owns this snapshot.
		Maybe<ArtifactDataResolution> preparedMetadata = delegate.resolver() instanceof PreparedArtifactDataResolver
				? delegate.resolver().resolveMetadata(artifactIdentification, operation) : null;
		File metadataFile = ArtifactAddressBuilder.build().root( localRepository.getAbsolutePath()).artifact(artifactIdentification).metaData( delegate.repositoryId()).toPath().toFile();
		
		ReadWriteLock lock = lockProvider.apply(metadataFile);
		
		// TODO : eventually update code to two stage locks : readlock while reading, write lock while writing
		Lock writeLock = lock.writeLock();
		
		writeLock.lock();
		
		try {
			boolean requiresUpdate = false;			
			if (!delegate.isLocalDelegate()) {
				// only check if update is required if delegate is not the 'local one'
				if (metadataFile.exists()) {
					logger.trace("metadata exists for " + ArtifactIdentification.asString(artifactIdentification) + " from " + delegate.repositoryId());
					requiresUpdate = FileCommons.requiresUpdate(metadataFile, duration, delegate.isDynamic());
				}
				else {			
					requiresUpdate = true;
				}
			}
			if (preparedMetadata != null) requiresUpdate = true;
			if (requiresUpdate) {				
				logger.trace("requiring update for metadata of " + ArtifactIdentification.asString(artifactIdentification) + " from " + delegate.repositoryId());
				// download and read at the same time..
				boolean downloaded = false;
				Reason error = null;
				Maybe<ArtifactDataResolution> metadataOptional = preparedMetadata != null ? preparedMetadata : delegate.resolver().resolveMetadata(artifactIdentification, operation);
				
				// there's a new metadata from remote 
				if (metadataOptional.isSatisfied()) {
					ArtifactDataResolution resolution = metadataOptional.get();
					
					logger.trace("downloading " + ArtifactIdentification.asString(artifactIdentification) + " metadata from " + resolution.repositoryId());
					
					Reason downloadFailure;
                    try(var timing=OperationTiming.measure(operation,"mc.metadata.install")){downloadFailure = Downloads.downloadReasoned(metadataFile, resolution::openStream);}

					if (downloadFailure == null) {
						downloaded = true;
					}
					else {
						if (!(downloadFailure instanceof NotFound)) {
							error = downloadFailure;
						}
					}
					
				} else {
					Reason whyUnsatisfied = metadataOptional.whyUnsatisfied();
					
					if (!(whyUnsatisfied instanceof NotFound)) {
						error = whyUnsatisfied;
					}
				}
				
				if (error != null) {
					throw new ReasonException( //
							TemplateReasons.build(MetaDataDownloadFailed.T) //
							.assign(MetaDataDownloadFailed::setTargetPath, metadataFile.getAbsolutePath())//
							//.text("cannot update locally stored maven-metadata file  [" + metadataFile.getAbsolutePath() + "]") //
							.cause(error)
							.toReason());
				}
				
				if (downloaded) {
					// TODO: why this?
					// if successfully downloaded, delete the marker if there's one
					FileCommons.removeMarkerFile(lockProvider, metadataFile);				
				}
				// if we had to update, but couldn't, we just load the outdated file if it's there 
				if (!downloaded && (!metadataFile.exists() || preparedMetadata != null && metadataOptional.isUnsatisfiedBy(NotFound.T))) {
					MavenMetaData metadata = createEmptyMetadata(artifactIdentification);
					// if we're told to store the 'empty' metadata, do so
					if (delegate.cacheDefaultMetadataFile()) {
						logger.trace("create empty metadata file for " + ArtifactIdentification.asString(artifactIdentification) + " from " + delegate.repositoryId());
						try (FileOutputStream out = new FileOutputStream(metadataFile)) {
							metadataMarshaller.marshall(out, metadata);				
						} catch (Exception e) {
							String msg = "cannot write default maven-metadata file  [" + metadataFile.getAbsolutePath() + "]";
							throw new IllegalStateException(msg);				
						}					
					}
					return metadata;
				}
			}
			if (metadataFile.exists()) {
				// no update, just read the file
				try (var timing=OperationTiming.measure(operation,"mc.metadata.parse"); InputStream in = new BufferedInputStream(new FileInputStream(metadataFile), IOTools.SIZE_64K)) {
					return (MavenMetaData) metadataMarshaller.unmarshall(in);
				}
				catch (Exception e) {
					String msg = "cannot read maven-metadata file  [" + metadataFile.getAbsolutePath() + "]";
					throw new IllegalStateException(msg);
				}						
			}
			else {
				// no local file -> return empty metadata
				MavenMetaData metadata = createEmptyMetadata(artifactIdentification);				
				return metadata;
			}
		}		
		finally {
			writeLock.unlock();
		}				
	}

	private MavenMetaData createEmptyMetadata(ArtifactIdentification artifactIdentification) {
		MavenMetaData metadata = MavenMetaData.T.create();
		metadata.setGroupId( artifactIdentification.getGroupId());
		metadata.setArtifactId( artifactIdentification.getArtifactId());
		return metadata;
	}
	
	/**
	 * loader function for {@link ArtifactDataResolution}
	 * @param partIdentification - an {@link EqProxy} of the {@link CompiledPartIdentification}
	 * @return - an {@link Optional} with the {@link ArtifactDataResolution} or an empty one
	 */
	private Maybe<ArtifactDataResolution> loadPartData( EqProxy<CompiledPartIdentification> partIdentification, OperationContext operation){ try(var timing = OperationTiming.measure(operation,"mc.part.acquire")) {
		
		CompiledPartIdentification cpi = partIdentification.get();
		
		List<PartAvailabilityAccess> partAvailabilityAccesses = operation.states().acquire(operationAccesses, OperationCache::new).get(HashComparators.compiledArtifactIdentification.eqProxy(cpi), () -> loadPartAvailabilityAccesses(HashComparators.compiledArtifactIdentification.eqProxy(cpi), operation));
		
		LazyInitialized<Reason> availabilityProblem = new LazyInitialized<>(() -> TemplateReasons.build(UnresolvedPart.T).assign( UnresolvedPart::setPart, cpi).toReason());
		
		// TODO : potential for parallel resolving on UNKNOWN 
		for (PartAvailabilityAccess pa : partAvailabilityAccesses) {
            var known = candidateAvailability(pa,cpi,operation);
            if (known.isUnsatisfied()) {
                if (!known.isUnsatisfiedBy(NotFound.T)) availabilityProblem.get().getReasons().add(known.whyUnsatisfied());
                continue;
            }
            PartAvailability availability = known.get();
			switch (availability) {
				case available: {
					var existing = ensureExistingPart(pa,cpi,operation);
					if (existing.isUnsatisfiedBy(NotFound.T)) { rememberAvailability(pa,cpi,PartAvailability.unavailable); continue; }
					return existing;
				}
				case unavailable: 
					continue;					
				case unknown: 
					Maybe<ArtifactDataResolution> candidate = tryUnknownPart( pa, cpi, operation);
					if (candidate.isSatisfied()) {
						return candidate;
					}
					else if (candidate.isUnsatisfiedBy(NotFound.T)) {
						continue;
					}
					else {
						availabilityProblem.get().getReasons().add(
							TemplateReasons.build(InaccessiblePart.T) //
								.assign( InaccessiblePart::setPart, cpi) //
								.assign( InaccessiblePart::setRepositoryId,  pa.repository().getName())
								//.text("Unaccessible part [" + PartIdentification.asString(cpi) + "] for repo " + pa.repository().getName()) //
								.cause(candidate.whyUnsatisfied()) //
								.toReason()
						);
						break;
					}
				default:
					break;				
			}			
		}
		
		if (availabilityProblem.isInitialized())
			return availabilityProblem.get().asMaybe();
		
				
		return TemplateReasons.build(UnresolvedPart.T)
								.enrich(r -> r.setPart(PartIdentification.from(cpi)))
								.enrich(r -> r.setArtifact(CompiledArtifactIdentification.from(cpi)))
								.toMaybe();							
	 } }

	/**
	 * loader functions for local maven metadata
	 */
	private Set<EqProxy<Version>> loadLocalMetaData( EqProxy<ArtifactIdentification> eqProxy) {
		ArtifactIdentification ai = eqProxy.get();
		File file = ArtifactAddressBuilder.build().root( localRepository.getAbsolutePath()).artifact(ai).metaData("local").toPath().toFile();

		ReadWriteLock lock = lockProvider.apply(file);
		Lock readLock = lock.readLock();
		readLock.lock();

		try {
			if (file.exists()) {
				Set<EqProxy<Version>> versions = new HashSet<>(); 
				try (InputStream in = new FileInputStream( file)){
					MavenMetaData md = (MavenMetaData) metadataMarshaller.unmarshall(in);
					Versioning versioning = md.getVersioning();
					if (versioning == null) {
						return Collections.emptySet();
					}
					for (Version version : versioning.getVersions()) {
						versions.add( HashComparators.version.eqProxy(version));
					}
					return versions;
				}
				catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			}
			else {
				return Collections.emptySet();
			}
		}
		finally {
			readLock.unlock();
		}
	}
	

	/**
	 * called if a part is marked as 'unknown' 
	 * @param pa - the corresponding {@link PartAvailabilityAccess} to 
	 * @param cpi - the {@link CompiledPartIdentification}
	 * @return - 
	 */
	private Maybe<ArtifactDataResolution> tryUnknownPart(PartAvailabilityAccess pa, CompiledPartIdentification cpi, OperationContext operation) {
		File part = ArtifactAddressBuilder.build().root(localRepository.getAbsolutePath()).compiledArtifact(cpi).part(cpi, pa.getActualVersion()).toPath().toFile();

		Maybe<ArtifactDataResolution> optional = pa.repoDelegate().resolver().resolvePart(cpi, cpi, pa.getActualVersion(), operation);
		if (!optional.isSatisfied()) {
			rememberAvailability(pa,cpi, PartAvailability.unavailable);
			return optional;
		}
		
		ArtifactDataResolution resolve = optional.get();
		if (resolve instanceof DirectCacheArtifactDataResolution) {
			Reason failure=downloadPart(cpi,part,resolve); if(failure!=null)return failure.asMaybe();
		} else if (part.exists()) {
			if (!resolve.isBacked()) {
				rememberAvailability(pa,cpi, PartAvailability.unavailable);
				return Reasons.build(NotFound.T).toMaybe();
			}
		}
		else {
			try {
				Reason reason = downloadPart(cpi, part, resolve);
 
				if (reason != null) {
					if (reason instanceof NotFound) {
						rememberAvailability(pa,cpi, PartAvailability.unavailable);
					}
					
					return reason.asMaybe();	
				}
			}
			catch (Exception e) {
				return InternalError.from(e, "could not determine existence of " + cpi.asString()).asMaybe();
			}
		}
		
		rememberAvailability(pa,cpi, PartAvailability.available);
		FileResource resource = FileResource.T.create();
		resource.setPath( part.getAbsolutePath());
		resource.setName( part.getName());						
		BasicArtifactDataResolution basicArtifactDataResolution = new BasicArtifactDataResolution(resource);
		basicArtifactDataResolution.setRepositoryId(pa.repository().getName());
		return Maybe.complete(basicArtifactDataResolution);		
	}

	private Maybe<ArtifactDataResolution> ensureExistingPart(PartAvailabilityAccess pa, CompiledPartIdentification cpi, OperationContext operation) {return ensureExistingPart(pa,cpi,operation,pa.getActualVersion(),false);}
    private Maybe<ArtifactDataResolution> ensureExistingPart(PartAvailabilityAccess pa,CompiledPartIdentification cpi,OperationContext operation,Version actualVersion,boolean preserveReason){
		if (!pa.repoDelegate().isCachable()) {
			return pa.repoDelegate().resolver().resolvePart(cpi, cpi, actualVersion, operation);
		}
		
		File part = ArtifactAddressBuilder.build().root(localRepository.getAbsolutePath()).compiledArtifact(cpi).part(cpi, actualVersion).toPath().toFile();
		if (!part.exists() || pa.repoDelegate().resolver() instanceof PreparedArtifactDataResolver) {
			// versions can be used.. CAI version : 1.0.1-SNAPSHOT, CPI version 1.0.1-20210702.145253-10815
			Maybe<ArtifactDataResolution> optional = pa.repoDelegate().resolver().resolvePart(cpi, cpi, actualVersion, operation);
			if (!optional.isSatisfied())  {
				if (preserveReason || optional.isUnsatisfiedBy(NotFound.T)) return optional;
				if (!pa.repository().getOffline()) {					
					String msg = "cannot resolve part [" + cpi.asString() + "] (actual part version : " + actualVersion.asString() + ") repository [" + pa.repoDelegate().repositoryId() + "]";
					throw new IllegalStateException(msg);
				}
				else {
					return TemplateReasons.build(UnresolvedPart.T)
											.enrich(r -> r.setPart(PartIdentification.from(cpi)))
											.enrich(r -> r.setArtifact(CompiledArtifactIdentification.from(cpi)))
											.toMaybe();
				}
			}
			ArtifactDataResolution resolve = optional.get();
			Reason reason = downloadPart(cpi, part, resolve);
			if (reason != null) {
				return Maybe.empty(reason);
			}
		
		}
		
		FileResource resource = FileResource.T.create();
		resource.setPath( part.getAbsolutePath());
		resource.setName( part.getName());						
		resource.setFileSize(part.length());
		
		BasicArtifactDataResolution basicArtifactDataResolution = new BasicArtifactDataResolution(resource);
		basicArtifactDataResolution.setRepositoryId(pa.repository().getName());
		return Maybe.complete(basicArtifactDataResolution);

	}
	
	private Reason downloadPart(CompiledPartIdentification cdi, File part, ArtifactDataResolution artifactDataResolution) {
		logger.trace("downloading " + cdi.asString() + " from " + artifactDataResolution.repositoryId());
		if (artifactDataResolution instanceof DirectCacheArtifactDataResolution direct) return direct.downloadTo(part,lockProvider);
		return Downloads.downloadLocked(cdi, artifactDataResolution.repositoryId(), part, artifactDataResolution::openStream, lockProvider);
	}

	@Override
	public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification identification, PartIdentification partIdentification, Version partVersionOverride) {
		return resolvePart(identification,partIdentification,partVersionOverride,OperationContext.create());
	}
	
	@Override
	public Maybe<List<VersionInfo>> getVersionsReasoned(ArtifactIdentification artifactIdentification) {
		return getVersionsReasoned(artifactIdentification,OperationContext.create());
	}

	@Override
	public List<VersionInfo> getVersions(ArtifactIdentification artifactIdentification) {	
		return getVersionsReasoned(artifactIdentification).get();
	}
	@Override
	public Maybe<List<PartReflection>> getAvailablePartsOfReasoned( CompiledArtifactIdentification compiledArtifactIdentification) {
		List<PartReflection> result = new ArrayList<>();
		
		var lazyReason = new LazyInitialized<Reason>(() -> TemplateReasons.build(PartReflectionFailure.T).toReason());
		
		// TODO : check if locally installed ?
		List<PartAvailabilityAccess> partAvailabilityAccesses = partAvailabilityAccessCache.get( HashComparators.compiledArtifactIdentification.eqProxy(compiledArtifactIdentification));
		for (PartAvailabilityAccess pa : partAvailabilityAccesses) {			
			ArtifactPartResolverPersistenceDelegate repoDelegate = pa.repoDelegate();

			if (!repoDelegate.artifactFilter().matches(compiledArtifactIdentification))
				continue;
			
			if (!repoDelegate.isLocalDelegate()){
				var partsOfMaybe = repoDelegate.resolver().getPartsOfReasoned(compiledArtifactIdentification);
				
				if (partsOfMaybe.isUnsatisfied()) {
					if (partsOfMaybe.isUnsatisfiedBy(NotFound.T))
						continue;
					else
						lazyReason.get().getReasons().add(partsOfMaybe.whyUnsatisfied());
				}

				List<PartReflection> partsOf = partsOfMaybe.get();
				result.addAll( partsOf);

				// PGA 20.8.2025 - The repoDelegate resolvers are not reliable in passing NotFound.
				// They often return an empty result instead, so we can't just break here.
				if (!partsOf.isEmpty())
					if (repoDelegate.repositoryDominanceFilter().matches(compiledArtifactIdentification))
						break;

			} else {
				// handle local repository here 
				@Nullable
				Set<EqProxy<Version>> set = localVersionsCache.get( HashComparators.artifactIdentification.eqProxy( compiledArtifactIdentification));
				if (set == null || !set.contains( HashComparators.version.eqProxy(compiledArtifactIdentification.getVersion()))) {
					continue;
				}
				Set<CompiledPartIdentification> availableParts = pa.getAvailableParts();
				result.addAll( PartReflectionCommons.transpose(availableParts, "local"));
			}					
		}
		
		if (lazyReason.isInitialized())
			return Maybe.incomplete(result, lazyReason.get());
					
		return Maybe.complete(result);
	}
	
	

 private final OperationStates.Key<OperationCache<Object,Maybe<List<VersionInfo>>>> operationVersions = OperationStates.key();
 private final OperationStates.Key<OperationCache<Object,Maybe<ArtifactDataResolution>>> operationParts = OperationStates.key();
 private final OperationStates.Key<OperationCache<Object,List<PartAvailabilityAccess>>> operationAccesses = OperationStates.key();
 @Override public Maybe<List<VersionInfo>> getVersionsReasoned(ArtifactIdentification id, OperationContext operation) {
  var key = HashComparators.artifactIdentification.eqProxy(id);
  return operation.states().acquire(operationVersions, OperationCache::new).get(key, () -> loadVersions(key, operation));
 }
 @Override public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id, PartIdentification part, Version override, OperationContext operation) {
  var key = HashComparators.compiledPartIdentification.eqProxy(CompiledPartIdentification.from(id,part));
  return operation.states().acquire(operationParts, OperationCache::new).get(key, () -> loadPartData(key, operation));
 }


 @Override public Maybe<CompiledArtifact> resolveCompiledDescriptor(CompiledArtifactIdentification id,OperationContext operation){
  var pom=CompiledPartIdentification.from(id,com.braintribe.devrock.mc.api.commons.PartIdentifications.pom);
  var accesses=operation.states().acquire(operationAccesses,OperationCache::new).get(HashComparators.compiledArtifactIdentification.eqProxy(id),()->loadPartAvailabilityAccesses(HashComparators.compiledArtifactIdentification.eqProxy(id),operation));
  for(var pa:accesses){
   if(!pa.repoDelegate().artifactFilter().matches(pom))continue;
   var resolver=pa.repoDelegate().resolver();
   if(resolver instanceof com.braintribe.devrock.mc.api.resolver.CompiledDescriptorProvider provider){
    var preferred=provider.prepareCompiledDescriptor(id,operation);if(preferred.isUnsatisfied()){if(preferred.isUnsatisfiedBy(NotFound.T))continue;return preferred.emptyCast();}
    var descriptor=CompiledPartIdentification.from(id,preferred.get().part());
    var data=ensureExistingPart(pa,descriptor,operation,preferred.get().resolvedVersion(),true);if(data.isUnsatisfied())return data.emptyCast();
    var compiled=provider.readCompiledDescriptor(id,data.get(),operation);if(compiled.isSatisfied())com.braintribe.devrock.mc.api.context.ArtifactDescriptorOrigins.remember(operation,compiled.get(),preferred.get().part(),data.get());return compiled;
   }
   var known=candidateAvailability(pa,pom,operation);if(known.isUnsatisfied())return known.emptyCast();
   // Never jump over an earlier local/ordinary repository merely because it lacks this optimization.
   if(known.get()!=PartAvailability.unavailable)break;
  }
  return com.braintribe.gm.model.reason.Reasons.build(com.braintribe.gm.model.reason.essential.UnsupportedOperation.T).text("Selected origin requires ordinary POM compilation").toMaybe();
 }
 private void rememberAvailability(PartAvailabilityAccess pa, CompiledPartIdentification cpi, PartAvailability availability) {
  if (!(pa instanceof com.braintribe.devrock.mc.core.repository.local.SnapshotPartAvailabilityAccess)) pa.setAvailablity(cpi,availability);
 }

 private record CandidateKey(ArtifactPartResolverPersistenceDelegate repository, String part) {}
 private record BulkCandidate(PartAvailabilityAccess access, CachePartTransfer transfer, PartAvailability availability) {}
 private final OperationStates.Key<java.util.concurrent.ConcurrentMap<CandidateKey,Reason>> transferFailures = OperationStates.key();

 /** Shared candidate semantics for single and bulk selection. */
 private Maybe<PartAvailability> candidateAvailability(PartAvailabilityAccess pa,CompiledPartIdentification cpi,OperationContext operation) {
  if(!pa.repoDelegate().artifactFilter().matches(cpi)) return Maybe.complete(PartAvailability.unavailable);
  Reason rejected=operation.states().acquire(transferFailures,java.util.concurrent.ConcurrentHashMap::new).get(new CandidateKey(pa.repoDelegate(),cpi.asString()));
  if(rejected!=null)return rejected.asMaybe();
  PartAvailability stored=pa.getAvailability(cpi);
  if(pa.repoDelegate().resolver() instanceof PreparedArtifactDataResolver prepared){
   var known=prepared.availability(cpi,operation);if(known.isUnsatisfied())return known;
   if(known.get()!=PartAvailability.unknown && known.get()!=stored)rememberAvailability(pa,cpi,known.get());
   return known;
  }
  return Maybe.complete(stored);
 }

 @Override public boolean supportsBulkParts() { return delegates.stream().anyMatch(delegate->delegate.resolver() instanceof BulkArtifactDataResolver); }

 /** Conservative first pass: never jump over an earlier ordinary/unknown repository. */
 @Override public java.util.Map<CompiledPartIdentification,Maybe<ArtifactDataResolution>> resolveBulkParts(java.util.List<CompiledPartIdentification> parts,OperationContext operation) {
  if(!supportsBulkParts())return java.util.Collections.emptyMap();
  var results=new java.util.LinkedHashMap<CompiledPartIdentification,Maybe<ArtifactDataResolution>>();
  var groups=new java.util.LinkedHashMap<BulkArtifactDataResolver,java.util.List<BulkCandidate>>();
  var cache=operation.states().acquire(operationParts,OperationCache::new);
  for(var cpi:parts){
   var cached=cache.find(HashComparators.compiledPartIdentification.eqProxy(cpi));
   if(cached!=null){results.put(cpi,cached);continue;}
   try{
    var key=HashComparators.compiledArtifactIdentification.eqProxy(cpi);
    var accesses=operation.states().acquire(operationAccesses,OperationCache::new).get(key,()->loadPartAvailabilityAccesses(key,operation));
    for(var pa:accesses){
     var available=candidateAvailability(pa,cpi,operation);
     if(available.isUnsatisfied()){if(available.isUnsatisfiedBy(NotFound.T))continue;break;}
     if(available.get()==PartAvailability.unavailable)continue;
     if(!pa.repoDelegate().isCachable() || !(pa.repoDelegate().resolver() instanceof BulkArtifactDataResolver bulk))break;
     var selected=bulk.resolvePart(cpi,cpi,pa.getActualVersion(),operation);
     if(selected.isUnsatisfied()){
      if(selected.isUnsatisfiedBy(NotFound.T)){rememberAvailability(pa,cpi,PartAvailability.unavailable);operation.states().acquire(transferFailures,java.util.concurrent.ConcurrentHashMap::new).put(new CandidateKey(pa.repoDelegate(),cpi.asString()),selected.whyUnsatisfied());continue;}
      break;
     }
     File target=ArtifactAddressBuilder.build().root(localRepository.getAbsolutePath()).compiledArtifact(cpi).part(cpi,pa.getActualVersion()).toPath().toFile();
     groups.computeIfAbsent(bulk,ignored->new java.util.ArrayList<>()).add(new BulkCandidate(pa,new CachePartTransfer(cpi,selected.get(),target),available.get()));
     break;
    }
   }catch(Exception e){results.put(cpi,InternalError.from(e,"Cannot select bulk part "+cpi.asString()).asMaybe());}
  }
  for(var group:groups.entrySet()){
   java.util.Map<CachePartTransfer,Reason> outcomes;
   try{outcomes=java.util.Objects.requireNonNull(group.getKey().downloadParts(group.getValue().stream().map(BulkCandidate::transfer).toList(),lockProvider,operation));}
   catch(Exception e){outcomes=new java.util.HashMap<>();for(var candidate:group.getValue())outcomes.put(candidate.transfer(),InternalError.from(e,"Bulk transport failed"));}
   for(var candidate:group.getValue()){
    var transfer=candidate.transfer();if(!outcomes.containsKey(transfer))continue;
    Reason failure=outcomes.get(transfer);var cpi=transfer.part();
    if(failure==null&&!transfer.target().isFile())failure=Reasons.build(InternalError.T).text("Bulk transport did not publish its cache target").toReason();
    if(failure!=null){
     operation.states().acquire(transferFailures,java.util.concurrent.ConcurrentHashMap::new).put(new CandidateKey(candidate.access().repoDelegate(),cpi.asString()),failure);
     if(failure instanceof NotFound){rememberAvailability(candidate.access(),cpi,PartAvailability.unavailable);continue;}
     if(candidate.availability()==PartAvailability.unknown)continue;
     Maybe<ArtifactDataResolution> failed=failure.asMaybe();results.put(cpi,failed);cache.get(HashComparators.compiledPartIdentification.eqProxy(cpi),()->failed);continue;
    }
    rememberAvailability(candidate.access(),cpi,PartAvailability.available);
    var resource=FileResource.T.create();resource.setPath(transfer.target().getAbsolutePath());resource.setName(transfer.target().getName());resource.setFileSize(transfer.target().length());
    var resolved=new BasicArtifactDataResolution(resource);resolved.setRepositoryId(candidate.access().repoDelegate().repositoryId());
    Maybe<ArtifactDataResolution> result=Maybe.complete(resolved);results.put(cpi,result);
    cache.get(HashComparators.compiledPartIdentification.eqProxy(cpi),()->result);
   }
  }
  return results;
 }
}
