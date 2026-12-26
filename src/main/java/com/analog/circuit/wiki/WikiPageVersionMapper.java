package com.analog.circuit.wiki;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.UUID;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
public interface WikiPageVersionMapper extends BaseMapper<WikiPageVersion> {
    @Select("SELECT * FROM wiki_page_version WHERE page_id = #{pageId} AND version_number = #{version}")
    WikiPageVersion selectVersion(@Param("pageId") UUID pageId, @Param("version") int version);
}
