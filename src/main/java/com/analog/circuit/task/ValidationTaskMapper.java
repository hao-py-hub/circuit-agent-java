package com.analog.circuit.task;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.UUID;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface ValidationTaskMapper extends BaseMapper<ValidationTask> {
    @Select("SELECT * FROM validation_task WHERE id = #{id} FOR UPDATE")
    ValidationTask selectForUpdate(@Param("id") UUID id);
}
