package com.analog.circuit.wiki;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
public interface WikiCitationMapper extends BaseMapper<WikiCitation> {
    @Select("SELECT * FROM wiki_citation WHERE page_version_id = #{versionId} ORDER BY created_at")
    List<WikiCitation> selectByVersion(@Param("versionId") UUID versionId);
}
