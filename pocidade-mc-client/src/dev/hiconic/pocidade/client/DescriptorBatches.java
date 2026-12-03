// Licensed under the Apache License, Version 2.0.
package dev.hiconic.pocidade.client;

import java.util.*;
import dev.hiconic.pocidade.model.api.PreparedFile;

/** Transfer sizes are known after Prepare; unknown sizes reserve one maximum-size descriptor. */
final class DescriptorBatches {
 static List<List<PreparedFile>> split(List<PreparedFile> files,int maxEntries,long maxBytes){
  if(maxEntries<1||maxBytes<1)throw new IllegalArgumentException("Positive descriptor batch limits required");
  var batches=new ArrayList<List<PreparedFile>>();
  for(int start=0;start<files.size();){
   int end=start;long bytes=0;
   while(end<files.size()&&end-start<maxEntries){
    Long known=files.get(end).getSize();long size=known==null||known<0?16777216L:known;
    if(size>maxBytes)throw new IllegalArgumentException("Descriptor exceeds the bulk byte budget");
    if(end>start&&size>maxBytes-bytes)break;
    bytes+=size;end++;
   }
   batches.add(files.subList(start,end));start=end;
  }
  return batches;
 }
}
